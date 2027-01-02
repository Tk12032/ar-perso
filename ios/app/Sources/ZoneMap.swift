import CoreImage
import Game
import MapKit
import UIKit

/// Carte OpenStreetMap teintée « vieux papier », avec les lieux marqués à l'encre.
final class ZoneMap: NSObject, MapHost, MKMapViewDelegate {
    private final class Mark: MKPointAnnotation {
        var id: Int32 = 0
        var kind = ""
    }

    private let map = MKMapView()
    private let listener: MapListener
    private var wanted: [Mark] = []
    private var shown: [Mark] = []

    var view: Any { map }

    init(listener: MapListener) {
        self.listener = listener
        super.init()
        map.delegate = self
        map.isRotateEnabled = false
        map.isPitchEnabled = false
        map.showsCompass = false
        map.pointOfInterestFilter = .excludingAll
        map.overrideUserInterfaceStyle = .light
        map.addOverlay(PaperTiles(), level: .aboveLabels)
        map.setRegion(MKCoordinateRegion(center: .init(latitude: 50.64, longitude: 4.67),
                                         latitudinalMeters: 3000, longitudinalMeters: 3000), animated: false)
    }

    private func mark(_ id: Int32, _ lat: Double, _ lon: Double, _ kind: String) {
        let m = Mark()
        m.id = id
        m.kind = kind
        m.coordinate = .init(latitude: lat, longitude: lon)
        wanted.append(m)
    }

    func clear() { wanted = [] }
    func addPlace(id: Int32, lat: Double, lon: Double, selected: Bool) { mark(id, lat, lon, selected ? "selected" : "point") }
    func setPlayer(lat: Double, lon: Double) { mark(-1, lat, lon, "player") }

    func center(lat: Double, lon: Double) {
        map.setRegion(MKCoordinateRegion(center: .init(latitude: lat, longitude: lon),
                                         latitudinalMeters: 1500, longitudinalMeters: 1500), animated: false)
    }

    func commit() {
        // Ce qui n'a pas changé reste en place ; le joueur se déplace sans clignoter.
        var old = Dictionary(shown.map { ("\($0.id)/\($0.kind)", $0) }, uniquingKeysWith: { a, _ in a })
        var next: [Mark] = []
        for m in wanted {
            if let same = old.removeValue(forKey: "\(m.id)/\(m.kind)") {
                same.coordinate = m.coordinate
                next.append(same)
            } else {
                map.addAnnotation(m)
                next.append(m)
            }
        }
        let gone = shown.filter { s in !next.contains { $0 === s } }
        map.removeAnnotations(gone)
        shown = next
    }

    func mapView(_ mapView: MKMapView, rendererFor overlay: MKOverlay) -> MKOverlayRenderer {
        if let tiles = overlay as? MKTileOverlay { return MKTileOverlayRenderer(tileOverlay: tiles) }
        return MKOverlayRenderer(overlay: overlay)
    }

    func mapView(_ mapView: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
        guard let m = annotation as? Mark else { return nil }
        let v = mapView.dequeueReusableAnnotationView(withIdentifier: m.kind) ?? MKAnnotationView(annotation: m, reuseIdentifier: m.kind)
        v.annotation = m
        v.image = Self.icons[m.kind]
        v.displayPriority = .required
        v.isEnabled = m.kind != "player"
        return v
    }

    func mapView(_ mapView: MKMapView, didSelect view: MKAnnotationView) {
        guard let m = view.annotation as? Mark else { return }
        mapView.deselectAnnotation(m, animated: false)
        listener.onSelect(id: m.id)
    }

    private static let icons: [String: UIImage] = [
        "point": cross(UIColor(red: 0.48, green: 0.06, blue: 0.06, alpha: 1), 22, circled: false),
        "selected": cross(UIColor(red: 0.82, green: 0.09, blue: 0.09, alpha: 1), 30, circled: true),
        "player": player(),
    ]

    /// Traits légèrement de travers, comme tracés à la main.
    private static func cross(_ color: UIColor, _ s: CGFloat, circled: Bool) -> UIImage {
        UIGraphicsImageRenderer(size: CGSize(width: s, height: s)).image { _ in
            color.setStroke()
            let m = s * 0.28
            let p = UIBezierPath()
            p.move(to: CGPoint(x: m, y: m * 1.05)); p.addLine(to: CGPoint(x: s - m * 0.95, y: s - m))
            p.move(to: CGPoint(x: s - m, y: m * 0.9)); p.addLine(to: CGPoint(x: m * 1.1, y: s - m * 1.05))
            p.lineWidth = s * 0.09
            p.lineCapStyle = .round
            p.stroke()
            if circled {
                let o = UIBezierPath(ovalIn: CGRect(x: s * 0.08, y: s * 0.12, width: s * 0.85, height: s * 0.78))
                o.lineWidth = s * 0.05
                o.stroke()
            }
        }
    }

    private static func player() -> UIImage {
        let s: CGFloat = 22
        return UIGraphicsImageRenderer(size: CGSize(width: s, height: s)).image { _ in
            let ink = UIColor(red: 0.11, green: 0.16, blue: 0.27, alpha: 1)
            ink.setFill()
            ink.setStroke()
            UIBezierPath(ovalIn: CGRect(x: s * 0.34, y: s * 0.34, width: s * 0.32, height: s * 0.32)).fill()
            let arc = UIBezierPath(arcCenter: CGPoint(x: s / 2, y: s / 2), radius: s * 0.39,
                                   startAngle: 0.35, endAngle: 5.93, clockwise: true)
            arc.lineWidth = 1.3
            arc.stroke()
        }
    }
}

/// Tuiles OpenStreetMap passées en niveaux de gris réchauffés (même matrice que ZoneMap.kt).
private final class PaperTiles: MKTileOverlay {
    private let context = CIContext(options: [.workingColorSpace: NSNull()])
    private let session: URLSession = {
        let c = URLSessionConfiguration.default
        c.httpAdditionalHeaders = ["User-Agent": "FoundFootage-iOS/1.0"]
        c.urlCache = URLCache(memoryCapacity: 16 << 20, diskCapacity: 100 << 20)
        return URLSession(configuration: c)
    }()

    init() {
        super.init(urlTemplate: "https://tile.openstreetmap.org/{z}/{x}/{y}.png")
        canReplaceMapContent = true
        maximumZ = 19
    }

    override func loadTile(at path: MKTileOverlayPath, result: @escaping (Data?, Error?) -> Void) {
        fetch(url(forTilePath: path), retries: 2, result)
    }

    private func fetch(_ url: Foundation.URL, retries: Int, _ result: @escaping (Data?, Error?) -> Void) {
        session.dataTask(with: url) { [self] data, _, error in
            guard let data, let image = CIImage(data: data) else {
                // MapKit ne redemande pas une tuile ratée : sans nouvel essai, elle resterait vide.
                guard retries > 0 else { return result(nil, error ?? URLError(.cannotDecodeContentData)) }
                return DispatchQueue.global().asyncAfter(deadline: DispatchTime.now() + 1.5) { self.fetch(url, retries: retries - 1, result) }
            }
            let old = image.applyingFilter("CIColorMatrix", parameters: [
                "inputRVector": CIVector(x: 0.36, y: 0.62, z: 0.12, w: 0),
                "inputGVector": CIVector(x: 0.31, y: 0.55, z: 0.10, w: 0),
                "inputBVector": CIVector(x: 0.22, y: 0.40, z: 0.08, w: 0),
                "inputBiasVector": CIVector(x: 22.0 / 255, y: 14.0 / 255, z: 0, w: 0),
            ])
            let png = context.createCGImage(old, from: image.extent).flatMap { UIImage(cgImage: $0).pngData() }
            result(png ?? data, nil)
        }.resume()
    }
}
