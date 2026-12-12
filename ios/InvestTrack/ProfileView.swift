import CryptoKit
import SwiftUI

// El perfil se serializa como JSON para el llavero. La contraseña y el código se representan mediante hashes.
struct LocalProfile: Codable {
    let id: String
    let email: String
    var name: String
    var phone = ""
    var avatar = 0
    var passwordHash: Data
    let recoveryHash: Data

    static func digest(_ value: String, salt: String) -> Data {
        Data(SHA256.hash(data: Data((salt + ":" + value).utf8)))
    }
}

// Las cuentas se guardan en el llavero del iPhone. La sesión delimita cartera y favoritos.
@MainActor
final class LocalSession: ObservableObject {
    @Published private(set) var profile: LocalProfile?
    @Published private(set) var signedIn = false

    // UserDefaults recuerda la sesión. Los datos del perfil se recuperan del llavero.
    init() {
        let saved = UserDefaults.standard.string(forKey: "activeProfile")
        if saved == "guest" {
            signedIn = true
        } else if let saved, let profile = Self.lookup(saved) {
            open(profile)
        }
    }

    // El UUID delimita operaciones y favoritos de una cuenta. El modo invitado usa un propietario vacío.
    var owner: String? { profile?.id }

    func open(_ profile: LocalProfile?) {
        self.profile = profile
        signedIn = true
        UserDefaults.standard.set(profile?.email ?? "guest", forKey: "activeProfile")
    }

    func close() {
        UserDefaults.standard.removeObject(forKey: "activeProfile")
        profile = nil
        signedIn = false
    }

    func login(_ email: String, password: String) -> Bool {
        guard let profile = Self.lookup(Self.normalized(email)),
              profile.passwordHash == LocalProfile.digest(password, salt: profile.id) else { return false }
        open(profile)
        return true
    }

    // Crea una cuenta local única por correo y devuelve el código de recuperación para mostrarlo.
    func create(_ email: String, name: String, password: String) throws -> String {
        let email = Self.normalized(email)
        guard email.range(of: #"^[^@\s]+@[^@\s]+\.[^@\s]+$"#, options: .regularExpression) != nil,
              password.count >= 6, !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            throw AccountError.input
        }
        guard Self.lookup(email) == nil else { throw AccountError.duplicate }
        let id = UUID().uuidString
        let code = UUID().uuidString.replacingOccurrences(of: "-", with: "")
        let profile = LocalProfile(id: id, email: email, name: name.trimmingCharacters(in: .whitespacesAndNewlines),
                                   passwordHash: LocalProfile.digest(password, salt: id),
                                   recoveryHash: LocalProfile.digest(code, salt: id))
        try Self.save(profile)
        return code
    }

    // Comprueba el código contra el hash guardado antes de cambiar el hash de la contraseña.
    func reset(_ email: String, code: String, password: String) throws {
        guard password.count >= 6, var account = Self.lookup(Self.normalized(email)),
              account.recoveryHash == LocalProfile.digest(code.trimmingCharacters(in: .whitespacesAndNewlines)
                .replacingOccurrences(of: "-", with: "").uppercased(), salt: account.id) else {
            throw AccountError.recovery
        }
        account.passwordHash = LocalProfile.digest(password, salt: account.id)
        try Self.save(account)
    }

    func edit(name: String, phone: String, avatar: Int) throws {
        let name = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard var profile, !name.isEmpty else { throw AccountError.input }
        profile.name = name
        profile.phone = phone.trimmingCharacters(in: .whitespacesAndNewlines)
        profile.avatar = avatar
        try Self.save(profile)
        self.profile = profile
    }

    private static func normalized(_ email: String) -> String {
        email.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }

    private static func lookup(_ email: String) -> LocalProfile? {
        guard let data = Keychain.read(service: "InvestTrack.Profiles", account: email) else { return nil }
        return try? JSONDecoder().decode(LocalProfile.self, from: data)
    }

    private static func save(_ profile: LocalProfile) throws {
        let data = try JSONEncoder().encode(profile)
        guard Keychain.save(data, service: "InvestTrack.Profiles", account: profile.email) else {
            throw AccountError.storage
        }
    }
}

enum AccountError: Error {
    case input, duplicate, recovery, storage

    var message: LocalizedStringKey {
        switch self {
        case .input: "Revisa el nombre, el correo y la contraseña de al menos seis caracteres."
        case .duplicate: "Ese correo ya tiene una cuenta en este dispositivo."
        case .recovery: "Revisa el correo, el código y la nueva contraseña."
        case .storage: "No se pudo guardar el cambio."
        }
    }
}

// Es la entrada a inicio de sesión, registro, recuperación y modo invitado.
struct AccessView: View {
    @EnvironmentObject private var session: LocalSession
    @State private var email = ""
    @State private var password = ""
    @State private var error = false
    @State private var form: AccountForm.Mode?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Image("InvestTrackLogo").resizable().scaledToFit().frame(height: 110)
                        .frame(maxWidth: .infinity).accessibilityLabel("InvestTrack")
                }
                Section("Iniciar sesión") {
                    TextField("Correo electrónico", text: $email)
                        .textContentType(.username).keyboardType(.emailAddress).textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("Contraseña", text: $password).textContentType(.password)
                    if error { Text("El correo o la contraseña no coincide.").foregroundStyle(.red) }
                    Button("Iniciar sesión") { error = !session.login(email, password: password) }
                }
                Section {
                    Button("Crear cuenta") { form = .register }
                    Button("Recuperar contraseña") { form = .recover }
                    Button("Continuar como invitado") { session.open(nil) }
                }
            }
            .navigationTitle("InvestTrack")
            .investTrackStyle()
            .sheet(item: $form) { AccountForm(mode: $0, email: email) }
        }
    }
}

// Comparte campos entre registro y recuperación. El código generado se muestra al registrar la cuenta.
struct AccountForm: View {
    enum Mode: String, Identifiable {
        case register, recover
        var id: String { rawValue }
        var title: LocalizedStringKey { self == .register ? "Crear cuenta" : "Recuperar contraseña" }
    }
    let mode: Mode
    @State var email: String
    @State private var name = ""
    @State private var password = ""
    @State private var confirmation = ""
    @State private var code = ""
    @State private var generatedCode: String?
    @State private var error: LocalizedStringKey?
    @EnvironmentObject private var session: LocalSession
    @Environment(\.dismiss) private var dismiss

    init(mode: Mode, email: String) {
        self.mode = mode
        _email = State(initialValue: email)
    }

    var body: some View {
        NavigationStack {
            Form {
                if let generatedCode {
                    Section("Código de recuperación") {
                        Text("Guarda este código. Lo necesitarás para cambiar la contraseña si la olvidas.")
                        Text(generatedCode).font(.system(.body, design: .monospaced)).textSelection(.enabled)
                        Button("Ya guardé el código") { dismiss() }
                    }
                } else {
                    if mode == .register { TextField("Nombre", text: $name).textContentType(.name) }
                    TextField("Correo electrónico", text: $email)
                        .textContentType(.emailAddress).keyboardType(.emailAddress).textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    if mode == .recover {
                        TextField("Código de recuperación", text: $code).textInputAutocapitalization(.characters)
                            .autocorrectionDisabled()
                    }
                    SecureField("Nueva contraseña", text: $password).textContentType(.newPassword)
                    SecureField("Confirmar contraseña", text: $confirmation).textContentType(.newPassword)
                    if let error { Text(error).foregroundStyle(.red) }
                    Button(mode.title, action: submit)
                }
            }
            .navigationTitle(mode.title)
            .interactiveDismissDisabled(generatedCode != nil)
            .investTrackStyle()
            .toolbar {
                if generatedCode == nil {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
                }
            }
        }
    }

    private func submit() {
        guard password == confirmation else { error = "Las contraseñas no coinciden."; return }
        do {
            switch mode {
            case .register: generatedCode = try session.create(email, name: name, password: password)
            case .recover:
                try session.reset(email, code: code, password: password)
                dismiss()
            }
        } catch { self.error = (error as? AccountError)?.message ?? "No se pudo guardar el cambio." }
    }
}

// Edita los datos de cuenta y las preferencias de idioma y tema, comunes a esta instalación.
struct ProfileView: View {
    @EnvironmentObject private var session: LocalSession
    @AppStorage("appearance") private var theme = "system"
    @AppStorage("appLanguage") private var language = "es"
    @State private var edit = false
    @State private var confirmLogout = false

    var body: some View {
        Form {
            Section {
                if let profile = session.profile {
                    HStack(spacing: 16) {
                        Avatar(number: profile.avatar)
                        VStack(alignment: .leading) {
                            Text(profile.name).font(.headline)
                            Text(profile.email).foregroundStyle(.secondary)
                            if !profile.phone.isEmpty { Text(profile.phone) }
                        }
                    }
                    Button("Editar perfil") { edit = true }
                } else {
                    Label("Invitado", systemImage: "person.crop.circle")
                    Button("Iniciar sesión o crear cuenta") { session.close() }
                }
            }
            Section("Preferencias") {
                Picker("Tema", selection: $theme) {
                    Text("Sistema").tag("system")
                    Text("Claro").tag("light")
                    Text("Oscuro").tag("dark")
                }
                Picker("Idioma", selection: $language) {
                    Text("Español").tag("es")
                    Text("English").tag("en")
                }
                NavigationLink("Datos de mercado") { KeyForm(showCancel: false) }
                NavigationLink("Términos de uso") {
                    Form {
                        Text("InvestTrack es una aplicación educativa. Las operaciones usan un saldo ficticio de 1.000 USD.")
                        Text("Las cotizaciones proceden de Twelve Data y los lugares del mapa de OpenStreetMap.")
                        Text("La cuenta, las operaciones y los favoritos se guardan en este dispositivo.")
                    }.navigationTitle("Términos de uso").investTrackStyle()
                }
            }
            if session.profile != nil {
                Button("Cerrar sesión", role: .destructive) { confirmLogout = true }
            }
        }
        .navigationTitle("Perfil")
        .investTrackStyle()
        .confirmationDialog("Cerrar sesión", isPresented: $confirmLogout, titleVisibility: .visible) {
            Button("Cerrar sesión", role: .destructive) { session.close() }
        }
        .sheet(isPresented: $edit) {
            if let profile = session.profile {
                EditProfile(name: profile.name, phone: profile.phone, avatar: profile.avatar)
            }
        }
    }
}

private struct Avatar: View {
    let number: Int

    var body: some View {
        Group {
            if number == 0 { Image(systemName: "person.crop.circle.fill").resizable().foregroundStyle(.tint) }
            else { Image("Avatar\(number)").resizable() }
        }
        .scaledToFill().frame(width: 56, height: 56).clipShape(Circle()).accessibilityHidden(true)
    }
}

private struct EditProfile: View {
    @State var name: String
    @State var phone: String
    @State var avatar: Int
    @State private var error: LocalizedStringKey?
    @EnvironmentObject private var session: LocalSession
    @Environment(\.dismiss) private var dismiss

    init(name: String, phone: String, avatar: Int) {
        _name = State(initialValue: name)
        _phone = State(initialValue: phone)
        _avatar = State(initialValue: avatar)
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("Nombre", text: $name).textContentType(.name)
                TextField("Teléfono", text: $phone).textContentType(.telephoneNumber).keyboardType(.phonePad)
                Section("Foto de perfil") {
                    HStack {
                        ForEach(0..<4) { number in
                            Button { avatar = number } label: {
                                Avatar(number: number)
                                    .padding(3)
                                    .overlay { Circle().strokeBorder(.tint, lineWidth: avatar == number ? 2 : 0) }
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("Foto \(number + 1)")
                            .accessibilityAddTraits(avatar == number ? .isSelected : [])
                        }
                    }.frame(maxWidth: .infinity)
                }
                if let error { Text(error).foregroundStyle(.red) }
                Button("Guardar") {
                    do { try session.edit(name: name, phone: phone, avatar: avatar); dismiss() }
                    catch { self.error = (error as? AccountError)?.message ?? "No se pudo guardar el cambio." }
                }
            }
            .navigationTitle("Editar perfil")
            .investTrackStyle()
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } } }
        }
    }
}
