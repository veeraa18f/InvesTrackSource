// Inicialización. Crea el mapa y carga la cartografía de OpenStreetMap.
const map = L.map('map', {
    maxBounds: [[-85, -180], [85, 180]],
    minZoom: 3
}).setView([28.128, -15.433], 14);

map.attributionControl.setPrefix(false);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    maxZoom: 19,
    noWrap: true
}).addTo(map);

const markers = L.layerGroup().addTo(map);
const devicePosition = L.layerGroup().addTo(map);
const symbols = {atm: '$', crypto: '₿', exchange: '↔'};

// Comunicación con Android. Expone la posición, el zoom y el área visible.
function viewState() {
    const center = map.getCenter().wrap();
    return [center.lat, center.lng, map.getZoom()];
}

function visibleBounds() {
    const bounds = map.getBounds();
    return [Math.max(-90, bounds.getSouth()), Math.max(-180, bounds.getWest()),
        Math.min(90, bounds.getNorth()), Math.min(180, bounds.getEast()), map.getZoom()];
}

function moveMap(latitude, longitude, zoom) {
    map.setView([latitude, longitude], zoom, {animate: false});
}

function showMyLocation(latitude, longitude) {
    devicePosition.clearLayers();
    L.circleMarker([latitude, longitude], {radius: 8, color: '#ffffff', weight: 3,
        fillColor: '#1465c0', fillOpacity: 1}).addTo(devicePosition);
    moveMap(latitude, longitude, 14);
}

// Resultados. Dibuja los marcadores y los enlaces de cada lugar encontrado.
function showPlaces(places) {
    markers.clearLayers();
    for (const place of places) {
        const marker = document.createElement('span');
        marker.className = 'place-pin place-' + place.kind;
        marker.textContent = symbols[place.kind];
        marker.setAttribute('aria-hidden', 'true');
        const icon = L.divIcon({className: '', html: marker, iconSize: [30, 30], iconAnchor: [15, 15]});

        const popup = document.createElement('div');
        popup.className = 'place-popup';
        const title = document.createElement('strong');
        title.textContent = place.name;
        const type = document.createElement('p');
        type.textContent = place.category;
        const link = document.createElement('a');
        link.href = 'https://www.openstreetmap.org/?mlat=' + place.lat + '&mlon=' + place.lon
            + '#map=18/' + place.lat + '/' + place.lon;
        link.textContent = place.link;
        popup.append(title, type, link);

        L.marker([place.lat, place.lon], {
            icon, title: place.name, alt: place.name, zIndexOffset: place.kind === 'atm' ? 0 : 1000
        })
            .bindPopup(popup)
            .addTo(markers);
    }
}
