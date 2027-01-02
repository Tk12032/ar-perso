import AVFoundation

/// Caméra arrière : aperçu normal et images pour l'effet caméscope.
final class PhoneCamera: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
    let session = AVCaptureSession()
    /// Appelé hors du fil principal, avec la luminance de l'image, téléphone debout.
    var onFrame: ((CVPixelBuffer) -> Void)?

    private let queue = DispatchQueue(label: "camera")
    private let device = PhoneCamera.device
    private var torch = false
    private var observers: [NSObjectProtocol] = []

    private static let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back)

    /// Format 4:3, comme le capteur : tout le champ de vision est gardé en hauteur.
    private static let format: AVCaptureDevice.Format? = device?.formats
        .filter {
            let d = CMVideoFormatDescriptionGetDimensions($0.formatDescription)
            let type = CMFormatDescriptionGetMediaSubType($0.formatDescription)
            return d.width * 3 == d.height * 4 && d.width >= 1000
                && type == kCVPixelFormatType_420YpCbCr8BiPlanarFullRange
                && $0.videoSupportedFrameRateRanges.contains { $0.maxFrameRate >= 30 }
        }
        .min {
            CMVideoFormatDescriptionGetDimensions($0.formatDescription).width
                < CMVideoFormatDescriptionGetDimensions($1.formatDescription).width
        }

    /// Le champ annoncé par iOS suit le grand côté de l'image, donc la hauteur quand le téléphone est debout.
    static func verticalFov() -> Double {
        Double((format ?? device?.activeFormat)?.videoFieldOfView ?? 65)
    }

    func start() {
        let center = NotificationCenter.default
        // iOS éteint la lampe quand la caméra s'interrompt (appel, mise en veille) : on la rallume au retour.
        for name in [Notification.Name.AVCaptureSessionInterruptionEnded, .AVCaptureSessionDidStartRunning] {
            observers.append(center.addObserver(forName: name, object: session, queue: nil) { [weak self] _ in
                self?.queue.async { self?.applyTorch() }
            })
        }
        observers.append(center.addObserver(forName: .AVCaptureSessionRuntimeError, object: session, queue: nil) { [weak self] _ in
            self?.queue.async { self?.session.startRunning() }
        })
        queue.async { [self] in
            guard let device, let input = try? AVCaptureDeviceInput(device: device), session.canAddInput(input) else { return }
            session.beginConfiguration()
            session.addInput(input)
            if let format = Self.format, (try? device.lockForConfiguration()) != nil {
                session.sessionPreset = .inputPriority
                device.activeFormat = format
                device.unlockForConfiguration()
            } else {
                session.sessionPreset = .photo
            }
            let output = AVCaptureVideoDataOutput()
            output.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_420YpCbCr8BiPlanarFullRange]
            output.alwaysDiscardsLateVideoFrames = true
            output.setSampleBufferDelegate(self, queue: queue)
            if session.canAddOutput(output) { session.addOutput(output) }
            if let c = output.connection(with: .video), c.isVideoOrientationSupported { c.videoOrientation = .portrait }
            session.commitConfiguration()
            session.startRunning()
        }
    }

    func setTorch(_ on: Bool) {
        queue.async { [self] in torch = on; applyTorch() }
    }

    private func applyTorch() {
        guard let device, device.hasTorch, session.isRunning, (try? device.lockForConfiguration()) != nil else { return }
        let mode: AVCaptureDevice.TorchMode = torch ? .on : .off
        if device.isTorchModeSupported(mode) { device.torchMode = mode }
        device.unlockForConfiguration()
    }

    func stop() {
        observers.forEach(NotificationCenter.default.removeObserver)
        observers = []
        onFrame = nil
        queue.async { [self] in torch = false; applyTorch(); session.stopRunning() }
    }

    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        if let image = CMSampleBufferGetImageBuffer(sampleBuffer) { onFrame?(image) }
    }
}
