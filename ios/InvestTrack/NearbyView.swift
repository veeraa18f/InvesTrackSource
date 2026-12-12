import CoreLocation
import MapKit
import SwiftUI

// MapKit dibuja el mapa y la app consulta los puntos de interés del área visible.
struct NearbyView: View {
    private static let firstRegion = region(around: CLLocationCoordinate2D(latitude: 28.128, longitude: -15.433))
    @State private var camera: MapCameraPosition = .region(NearbyView.firstRegion)
    @State private var visible = NearbyView.firstRegion
    @State private var city = ""
    @State private var filter = PlaceFilter.all
    @State private var results: [NearbyPlace] = []
    @State private var selected: String?
    @State private var finding = false
    @State private var findingCity = false
    @State private var status: LocalizedStringKey = "Puedes buscar lugares en el área visible."
    @StateObject private var location = DeviceLocation()
    @EnvironmentObject private var market: MarketUpdates
    @FocusState private var cityFocused: Bool

    private var displayed: [NearbyPlace] { results.filter { filter.matches($0.kind) } }

    var body: some View {
        VStack(spacing: 8) {
            HStack {
                TextField("Ciudad o municipio", text: $city)
                    .textFieldStyle(.roundedBorder)
                    .focused($cityFocused)
                    .submitLabel(.search)
                    .onSubmit { Task { await findCity() } }
                Button { Task { await findCity() } } label: {
                    if findingCity { ProgressView() }
                    else { Image(systemName: "magnifyingglass").accessibilityLabel("Buscar ciudad") }
                }
                .disabled(findingCity || finding || city.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
            .padding(.horizontal)
            Picker("Tipo de lugar", selection: $filter) {
                ForEach(PlaceFilter.allCases) { type in Text(type.title).tag(type) }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal)
            Map(position: $camera, selection: $selected) {
                if let fix = location.fix {
                    Marker("Mi ubicación", systemImage: "location.fill", coordinate: fix.coordinate).tint(.blue)
                }
                ForEach(displayed) { place in
                    Marker(coordinate: place.coordinate) {
                        Label { place.titleText } icon: { Image(systemName: place.kind.icon) }
                    }
                        .tint(place.kind.tint)
                        .tag(place.id)
                }
            }
            .onMapCameraChange(frequency: .onEnd) { visible = $0.region }
            if let place = displayed.first(where: { $0.id == selected }) {
                HStack {
                    VStack(alignment: .leading) {
                        place.titleText.font(.headline)
                        Text(place.kind.title).font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Button("Cerrar") { selected = nil }
                }
                .padding(.horizontal)
            }
            VStack(alignment: .leading, spacing: 6) {
                if !market.online { Text("Sin conexión. El mapa puede mostrar contenido guardado.") }
                if let message = location.status { Text(message) }
                if finding { ProgressView("Buscando lugares…") }
                else { Text(status) }
                if !displayed.isEmpty { Text("Lugares visibles: \(displayed.count)") }
                Link("Datos © OpenStreetMap", destination: URL(string: "https://www.openstreetmap.org/copyright")!)
            }
            .font(.footnote)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal)
            HStack {
                Button("Mi ubicación", action: location.request).disabled(location.waiting || finding || findingCity)
                Spacer()
                Button("Buscar en esta zona") { Task { await search() } }
                    .buttonStyle(.borderedProminent)
                    .disabled(finding || findingCity || !market.online)
            }
            .padding([.horizontal, .bottom])
        }
        .navigationTitle("Mapa")
        .onChange(of: location.fix?.timestamp) { _, _ in
            if let fix = location.fix { center(on: fix.coordinate) }
        }
        .onChange(of: filter) { _, _ in
            selected = nil
            if !results.isEmpty {
                status = displayed.isEmpty ? "No se encontraron lugares de este tipo." : "Lugares encontrados."
            }
        }
    }

    private static func region(around coordinate: CLLocationCoordinate2D) -> MKCoordinateRegion {
        MKCoordinateRegion(center: coordinate, latitudinalMeters: 4_000, longitudinalMeters: 4_000)
    }

    private func center(on coordinate: CLLocationCoordinate2D) {
        visible = Self.region(around: coordinate)
        camera = .region(visible)
        selected = nil
        results = []
        status = "Puedes buscar lugares en el área visible."
    }

    // Convierte el nombre de la ciudad en coordenadas antes de consultar los puntos de interés.
    @MainActor private func findCity() async {
        let query = city.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty, !findingCity, !finding else { return }
        guard market.online else { status = "Conéctate a internet para buscar una ciudad."; return }
        cityFocused = false
        findingCity = true
        defer { findingCity = false }
        do {
            let places = try await CLGeocoder().geocodeAddressString(query)
            guard let coordinate = places.first?.location?.coordinate else {
                status = "No se encontró la ciudad."
                return
            }
            center(on: coordinate)
        } catch let error as CLError where error.code == .geocodeFoundNoResult {
            status = "No se encontró la ciudad."
        } catch {
            status = "No se pudo buscar la ciudad. Puedes reintentar."
        }
    }

    // Consulta el rectángulo visible y aplica el filtro de la pantalla sobre los resultados.
    @MainActor private func search() async {
        guard !finding, !findingCity, market.online else { return }
        guard let bounds = MapBounds(region: visible) else {
            status = "Acerca el mapa antes de buscar."
            return
        }
        finding = true
        selected = nil
        defer { finding = false }
        do {
            results = try await NearbyPlaces.shared.find(bounds)
            status = displayed.isEmpty ? "No se encontraron lugares de este tipo." : "Lugares encontrados."
        } catch {
            status = "No se pudo consultar el mapa. Puedes reintentar."
        }
    }
}

enum PlaceFilter: String, CaseIterable, Identifiable {
    case all, atm, crypto, exchange
    var id: String { rawValue }

    var title: LocalizedStringKey {
        switch self {
        case .all: "Todos"
        case .atm: "Cajeros"
        case .crypto: "Cripto"
        case .exchange: "Cambio"
        }
    }

    var icon: String {
        switch self {
        case .all: "mappin"
        case .atm: "banknote"
        case .crypto: "bitcoinsign.circle"
        case .exchange: "arrow.left.arrow.right"
        }
    }

    var tint: Color {
        switch self {
        case .all, .atm: .green
        case .crypto: .orange
        case .exchange: .purple
        }
    }

    func matches(_ kind: PlaceFilter) -> Bool { self == .all || self == kind }
}

struct NearbyPlace: Identifiable {
    let id: String
    let name: String
    let kind: PlaceFilter
    let latitude: Double
    let longitude: Double

    var coordinate: CLLocationCoordinate2D { .init(latitude: latitude, longitude: longitude) }
    var titleText: Text { name.isEmpty ? Text(kind.title) : Text(verbatim: name) }
}

// Valida el área antes de consultar Overpass y la divide si cruza el antimeridiano.
struct MapBounds {
    let boxes: [String]

    init?(region: MKCoordinateRegion) {
        let latitude = region.center.latitude
        let longitude = region.center.longitude
        let height = region.span.latitudeDelta
        let width = region.span.longitudeDelta
        guard [latitude, longitude, height, width].allSatisfy(\.isFinite),
              height > 0, width > 0, height <= 0.4, width <= 0.6 else { return nil }
        let south = max(-90, latitude - height / 2)
        let north = min(90, latitude + height / 2)
        let west = longitude - width / 2
        let east = longitude + width / 2
        func box(west: Double, east: Double) -> String {
            String(format: "(%.5f,%.5f,%.5f,%.5f)", locale: Locale(identifier: "en_US_POSIX"),
                   south, west, north, east)
        }
        if west < -180 { boxes = [box(west: west + 360, east: 180), box(west: -180, east: east)] }
        else if east > 180 { boxes = [box(west: west, east: 180), box(west: -180, east: east - 360)] }
        else { boxes = [box(west: west, east: east)] }
    }
}

// Consulta los mismos datos de OpenStreetMap que Android y reutiliza búsquedas durante cinco minutos.
actor NearbyPlaces {
    static let shared = NearbyPlaces()
    private let endpoints = [
        "https://overpass.openstreetmap.fr/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass-api.de/api/interpreter"
    ]
    // Mantiene en memoria hasta doce áreas. Solo reutiliza una respuesta si tiene menos de cinco minutos.
    private var recent: [String: (date: Date, places: [NearbyPlace])] = [:]

    func find(_ bounds: MapBounds) async throws -> [NearbyPlace] {
        let key = bounds.boxes.joined()
        if let result = recent[key], Date.now.timeIntervalSince(result.date) < 300 { return result.places }
        let selectors = [
            "nwr[amenity=atm]", "nwr[atm=yes]", "nwr[amenity=bureau_de_change]",
            #"nwr[amenity=vending_machine][vending~"bitcoin|cryptocurrency"]"#
        ]
        let clauses = bounds.boxes.flatMap { box in selectors.map { $0 + box + ";" } }.joined()
        let query = "[out:json][timeout:8];(" + clauses + ");out center 300;"
        // Prueba el siguiente servidor si el actual falla o devuelve una respuesta inválida.
        for endpoint in endpoints {
            try Task.checkCancellation()
            var components = URLComponents(string: endpoint)!
            components.queryItems = [URLQueryItem(name: "data", value: query)]
            var request = URLRequest(url: components.url!, timeoutInterval: 12)
            request.setValue("application/json", forHTTPHeaderField: "Accept")
            request.setValue("InvestTrack/1.0 (educational iOS project)", forHTTPHeaderField: "User-Agent")
            do {
                let (data, response) = try await URLSession.shared.data(for: request)
                guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                    continue
                }
                let places = try Self.parse(data)
                if recent.count >= 12, let oldest = recent.min(by: { $0.value.date < $1.value.date })?.key {
                    recent.removeValue(forKey: oldest)
                }
                recent[key] = (.now, places)
                return places
            } catch {
                try Task.checkCancellation()
            }
        }
        throw URLError(.cannotLoadFromNetwork)
    }

    // Convierte nodos y centros de OpenStreetMap en marcadores y clasifica su tipo.
    static func parse(_ data: Data) throws -> [NearbyPlace] {
        let payload = try JSONDecoder().decode(Payload.self, from: data)
        guard payload.remark == nil else { throw URLError(.cannotParseResponse) }
        return payload.elements.compactMap { element in
            guard let lat = element.center?.lat ?? element.lat, let lon = element.center?.lon ?? element.lon,
                  CLLocationCoordinate2DIsValid(.init(latitude: lat, longitude: lon)),
                  let tags = element.tags else { return nil }
            let crypto = ["currency:XBT", "currency:BTC", "payment:bitcoin", "payment:cryptocurrencies"]
                .contains { tags[$0] == "yes" } || ["bitcoin", "cryptocurrency"].contains {
                    tags["vending"]?.contains($0) == true
                }
            let kind: PlaceFilter
            if crypto { kind = .crypto }
            else if tags["amenity"] == "bureau_de_change" { kind = .exchange }
            else if tags["amenity"] == "atm" || tags["atm"] == "yes" { kind = .atm }
            else { return nil }
            let name = tags["name"]?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            return NearbyPlace(id: "\(element.type)/\(element.id)", name: name.isEmpty ? tags["operator"] ?? "" : name,
                               kind: kind, latitude: lat, longitude: lon)
        }
    }

    private struct Payload: Decodable {
        let remark: String?
        let elements: [Element]
    }

    private struct Element: Decodable {
        struct Center: Decodable { let lat: Double; let lon: Double }
        let id: Int64
        let type: String
        let lat: Double?
        let lon: Double?
        let center: Center?
        let tags: [String: String]?
    }
}

// Solicita acceso solo cuando la persona decide centrar el mapa en su ubicación.
final class DeviceLocation: NSObject, ObservableObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    @Published private(set) var fix: CLLocation?
    @Published private(set) var waiting = false
    @Published private(set) var status: LocalizedStringKey?

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
    }

    func request() {
        guard !waiting else { return }
        waiting = true
        status = "Buscando tu ubicación…"
        updateAuthorization()
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        if waiting && manager.authorizationStatus != .notDetermined { updateAuthorization() }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        waiting = false
        fix = locations.last
        status = fix == nil ? "No se obtuvo una ubicación." : "Mapa centrado en tu ubicación."
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: any Error) {
        waiting = false
        status = "No se obtuvo una ubicación. Puedes mover el mapa."
    }

    private func updateAuthorization() {
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .authorizedWhenInUse, .authorizedAlways: manager.requestLocation()
        default:
            waiting = false
            status = "Permiso denegado. Puedes mover el mapa y buscar lugares."
        }
    }
}

