import AudioToolbox
import AVFoundation
import CoreLocation
import CoreMotion
import Game
import UIKit

/// Services de l'iPhone demandés par le jeu (voir compat/Platform.kt).
final class PhonePlatform: NSObject, Platform, CLLocationManagerDelegate {
    private let location = CLLocationManager()
    private let motion = CMMotionManager()
    private var locationSink: LocationSink?
    private var locationAnswers: [PermissionAnswer] = []
    private var heading: CLHeading?
    /// Direction du nord magnétique dans le repère du gyroscope, lissée.
    private var north: SIMD2<Double>?
    /// true : la matrice d'iOS va du monde vers le téléphone (on la transpose). Vérifié avec la gravité.
    private var transposed = true

    override init() {
        super.init()
        location.delegate = self
        location.desiredAccuracy = kCLLocationAccuracyBest
        location.activityType = .fitness
        location.headingFilter = kCLHeadingFilterNone
    }

    // MARK: Autorisations

    private func isCamera(_ name: String) -> Bool { name.hasSuffix(".CAMERA") }
    private func isLocation(_ name: String) -> Bool { name.hasSuffix("_LOCATION") }

    func hasPermission(name: String) -> Bool {
        if isCamera(name) { return AVCaptureDevice.authorizationStatus(for: .video) == .authorized }
        if isLocation(name) {
            return [.authorizedWhenInUse, .authorizedAlways].contains(location.authorizationStatus)
        }
        return true // « activité physique » : inutile ici, les pas viennent de l'accéléromètre
    }

    func requestPermission(name: String, answer: PermissionAnswer) {
        if isCamera(name) {
            AVCaptureDevice.requestAccess(for: .video) { ok in
                DispatchQueue.main.async { answer.done(granted: ok) }
            }
        } else if isLocation(name), location.authorizationStatus == .notDetermined {
            locationAnswers.append(answer)
            location.requestWhenInUseAuthorization()
        } else {
            answer.done(granted: hasPermission(name: name))
        }
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        guard manager.authorizationStatus != .notDetermined else { return }
        let waiting = locationAnswers
        locationAnswers = []
        waiting.forEach { $0.done(granted: hasPermission(name: "_LOCATION")) }
    }

    func openSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
    }

    func vibrate(ms: Int32) {
        // iOS ne règle pas la durée d'une vibration : longue pour le passage, brève pour le reste.
        if ms >= 80 { AudioServicesPlaySystemSound(kSystemSoundID_Vibrate) }
        else { UIImpactFeedbackGenerator(style: .heavy).impactOccurred() }
    }

    // MARK: Position

    func startLocation(sink: LocationSink) {
        locationSink = sink
        location.startUpdatingLocation()
        location.startUpdatingHeading()
    }

    func stopLocation() {
        locationSink = nil
        location.stopUpdatingLocation()
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let l = locations.last, l.horizontalAccuracy >= 0 else { return }
        locationSink?.onLocation(lat: l.coordinate.latitude, lon: l.coordinate.longitude, accuracyM: Float(l.horizontalAccuracy))
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}

    func locationManager(_ manager: CLLocationManager, didUpdateHeading newHeading: CLHeading) { heading = newHeading }

    func locationManagerShouldDisplayHeadingCalibration(_ manager: CLLocationManager) -> Bool { false }

    func declination() -> Double {
        guard let h = heading, h.trueHeading >= 0 else { return 0 }
        return (h.trueHeading - h.magneticHeading).remainder(dividingBy: 360)
    }

    // MARK: Mouvement

    func startMotion(sink: MotionSink) {
        location.startUpdatingHeading()
        guard motion.isDeviceMotionAvailable else { return simulateMotion(sink) }
        motion.deviceMotionUpdateInterval = 1.0 / 100.0
        // Gyroscope sans accroche au nord : l'image ne saute jamais. Le nord est donné à part.
        motion.startDeviceMotionUpdates(using: .xArbitraryCorrectedZVertical, to: .main) { [weak self] data, _ in
            guard let self, let data else { return }
            self.push(data, to: sink)
        }
    }

    func stopMotion() {
        motion.stopDeviceMotionUpdates()
        simulation?.invalidate()
        simulation = nil
        north = nil
    }

    private func push(_ d: CMDeviceMotion, to sink: MotionSink) {
        let a = d.attitude.rotationMatrix
        let g = d.gravity
        // « Haut » vu du téléphone = −gravité = troisième ligne de la matrice téléphone → monde.
        let asColumn = abs(a.m13 + g.x) + abs(a.m23 + g.y) + abs(a.m33 + g.z)
        let asRow = abs(a.m31 + g.x) + abs(a.m32 + g.y) + abs(a.m33 + g.z)
        if abs(asColumn - asRow) > 0.3 { transposed = asColumn < asRow }
        let r = transposed
            ? [a.m11, a.m21, a.m31, a.m12, a.m22, a.m32, a.m13, a.m23, a.m33]
            : [a.m11, a.m12, a.m13, a.m21, a.m22, a.m23, a.m31, a.m32, a.m33]

        if let f = magneticField(d) {
            let v = SIMD2(r[0] * f.x + r[1] * f.y + r[2] * f.z, r[3] * f.x + r[4] * f.y + r[5] * f.z)
            let len = (v.x * v.x + v.y * v.y).squareRoot()
            if len > 1 { // microteslas ; presque rien à l'horizontale = mesure inutilisable
                let u = v / len
                north = north.map { $0 + (u - $0) * 0.02 } ?? u
            }
        }
        let offset = north.map { Float(Double.pi / 2 - atan2($0.y, $0.x)) } ?? .nan
        let acc = d.userAcceleration
        let m = r.map { Float($0) }
        sink.onMotion(m0: m[0], m1: m[1], m2: m[2], m3: m[3], m4: m[4], m5: m[5], m6: m[6], m7: m[7], m8: m[8],
                      northOffset: offset, ax: Float(acc.x * 9.81), ay: Float(acc.y * 9.81), az: Float(acc.z * 9.81))
    }

    private func magneticField(_ d: CMDeviceMotion) -> SIMD3<Double>? {
        let m = d.magneticField
        if m.accuracy != .uncalibrated { return SIMD3(m.field.x, m.field.y, m.field.z) }
        guard let h = heading, h.headingAccuracy >= 0 else { return nil }
        return SIMD3(h.x, h.y, h.z)
    }

    private var simulation: Timer?

    /// Simulateur (pas de capteurs) : téléphone tenu droit vers le nord, qui balaie lentement de gauche à droite.
    private func simulateMotion(_ sink: MotionSink) {
        #if targetEnvironment(simulator)
        let start = Date()
        simulation = Timer.scheduledTimer(withTimeInterval: 1 / 60, repeats: true) { _ in
            let yaw = Float(Date().timeIntervalSince(start)) * 0.35
            let c = cos(yaw), s = sin(yaw)
            sink.onMotion(m0: c, m1: 0, m2: -s, m3: -s, m4: 0, m5: -c, m6: 0, m7: 1, m8: 0,
                          northOffset: 0, ax: 0, ay: 0, az: 0)
        }
        #endif
    }

    // MARK: Vues

    func cameraVerticalFov() -> Double { PhoneCamera.verticalFov() }
    func createStage() -> StageHost { Stage() }
    func createMap(listener: MapListener) -> MapHost { ZoneMap(listener: listener) }
}
