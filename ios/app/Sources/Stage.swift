import AVFoundation
import Game
import GLTFKit2
import SceneKit
import UIKit

/// Une seule vue pour tout ce qui est derrière l'interface. De bas en haut :
/// image du caméscope, scène 3D transparente, aperçu normal de la caméra (caché quand le caméscope est en main).
final class Stage: NSObject, StageHost {
    private final class Layers: UIView {
        let footage = CALayer()
        let scene = SCNView()
        let preview = AVCaptureVideoPreviewLayer()
        private let previewHolder = UIView()
        var sceneScale: CGFloat = 1 { didSet { setNeedsLayout() } }
        var showsPreview = true { didSet { previewHolder.isHidden = !showsPreview } }

        override init(frame: CGRect) {
            super.init(frame: frame)
            backgroundColor = .black
            isUserInteractionEnabled = false
            clipsToBounds = true
            footage.contentsGravity = .resizeAspectFill
            footage.magnificationFilter = .nearest // gros pixels bien visibles
            layer.addSublayer(footage)
            scene.backgroundColor = .clear
            scene.isOpaque = false
            addSubview(scene)
            preview.videoGravity = .resizeAspectFill
            previewHolder.backgroundColor = .black
            previewHolder.layer.addSublayer(preview)
            addSubview(previewHolder)
        }

        required init?(coder: NSCoder) { fatalError("non utilisé") }

        override func layoutSubviews() {
            super.layoutSubviews()
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            footage.frame = bounds
            scene.frame = bounds
            scene.contentScaleFactor = UIScreen.main.scale * sceneScale
            previewHolder.frame = bounds
            preview.frame = bounds
            CATransaction.commit()
        }
    }

    private let layers = Layers()
    private let scene = SCNScene()
    private let cameraNode = SCNNode()
    private let camera = PhoneCamera()
    private let footage = Footage()
    private var link: CADisplayLink?
    private var listener: FrameListener?
    private var footageOn = false
    private let footageLock = NSLock()
    private var models: [Model] = []
    private var look = Look()
    private var fakeCamera: Timer?

    struct Look { var saturation: Float = 1, contrast: Float = 1, exposure: Float = 0 }

    var view: Any { layers }

    override init() {
        super.init()
        let lens = SCNCamera()
        lens.projectionDirection = .vertical
        lens.fieldOfView = 65
        lens.zNear = 0.05
        lens.zFar = 100
        cameraNode.camera = lens
        scene.rootNode.addChildNode(cameraNode)
        scene.background.contents = UIColor.clear
        addLight(.ambient, 350, nil)
        // Lumière principale accrochée à la caméra, un peu au-dessus : elle est éclairée pareil où qu'elle se tienne.
        addLight(.directional, 900, SCNVector3(-0.5, 0.35, 0), to: cameraNode)
        layers.scene.scene = scene
        layers.scene.pointOfView = cameraNode
        layers.scene.antialiasingMode = .multisampling4X // sans lui, les pupilles disparaissent de loin
        layers.scene.isPlaying = true
        layers.scene.rendersContinuously = true
        layers.preview.session = camera.session

        camera.onFrame = { [weak self] image in
            guard let self, self.footageLock.withLock({ self.footageOn }), let picture = self.footage.render(image) else { return }
            self.show(picture)
        }
        camera.start()
        #if targetEnvironment(simulator)
        startFakeCamera()
        #endif

        let link = CADisplayLink(target: Ticker { [weak self] t in
            self?.listener?.onFrame(nanos: Int64(t * 1e9))
        }, selector: #selector(Ticker.tick(_:)))
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    private func addLight(_ type: SCNLight.LightType, _ intensity: CGFloat, _ angles: SCNVector3?, to parent: SCNNode? = nil) {
        let node = SCNNode()
        node.light = SCNLight()
        node.light?.type = type
        node.light?.intensity = intensity
        if let angles { node.eulerAngles = angles }
        (parent ?? scene.rootNode).addChildNode(node)
    }

    private func show(_ picture: CGImage) {
        DispatchQueue.main.async { [layers] in
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            layers.footage.contents = picture
            CATransaction.commit()
        }
    }

    /// Simulateur : une fausse pièce en dégradé, pour voir l'effet caméscope sans caméra.
    private func startFakeCamera() {
        let w = Footage.width, h = Footage.height
        let luma = (0..<w * h).map { i in UInt8(min(40 + (i / w) * 110 / h + ((i % w) / 30 % 2) * 12, 255)) }
        fakeCamera = Timer.scheduledTimer(withTimeInterval: 0.07, repeats: true) { [weak self] _ in
            guard let self, self.footageOn else { return }
            luma.withUnsafeBufferPointer {
                if let p = self.footage.render(luma: $0.baseAddress!, width: w, height: h, stride: w) { self.show(p) }
            }
        }
    }

    // MARK: StageHost

    func loadModel(path: String) -> ModelHandle {
        let model = Model(path: path, look: look)
        models.append(model)
        scene.rootNode.addChildNode(model.node)
        return model
    }

    func setFrameListener(listener: FrameListener?) { self.listener = listener }

    func setCamera(m0: Float, m1: Float, m2: Float, m3: Float, m4: Float, m5: Float, m6: Float, m7: Float, m8: Float) {
        cameraNode.simdTransform = simd_float4x4(
            SIMD4(m0, m3, m6, 0), SIMD4(m1, m4, m7, 0), SIMD4(m2, m5, m8, 0), SIMD4(0, 0, 0, 1))
    }

    func setVerticalFov(degrees: Double) { cameraNode.camera?.fieldOfView = CGFloat(degrees) }

    func setLook(resolution: Float, saturation: Float, contrast: Float, exposure: Float) {
        layers.sceneScale = CGFloat(resolution)
        look = Look(saturation: saturation, contrast: contrast, exposure: exposure)
        models.forEach { $0.apply(look) }
    }

    func setTorch(on: Bool) { camera.setTorch(on) }

    func setFootage(on: Bool) {
        footageLock.withLock { footageOn = on }
        layers.showsPreview = !on
        if !on { layers.footage.contents = nil }
    }

    func setClean(on: Bool) { footage.clean = on }
    func setGlitch(amount: Float) { footage.glitch = amount }

    func close() {
        link?.invalidate()
        link = nil
        listener = nil
        fakeCamera?.invalidate()
        camera.stop()
        layers.scene.isPlaying = false
        layers.scene.scene = nil
    }
}

/// CADisplayLink garde sa cible en mémoire : cet intermédiaire évite de garder toute la scène.
private final class Ticker: NSObject {
    private let action: (CFTimeInterval) -> Void
    init(_ action: @escaping (CFTimeInterval) -> Void) { self.action = action }
    @objc func tick(_ link: CADisplayLink) { action(link.timestamp) }
}

/// Un modèle .glb du jeu, partagé avec Android.
final class Model: NSObject, ModelHandle {
    let node = SCNNode()
    private var players: [String: SCNAnimationPlayer] = [:]
    private var named: [(name: String, material: SCNMaterial)] = []

    init(path: String, look: Stage.Look) {
        super.init()
        node.isHidden = true
        guard let url = Bundle.main.url(forResource: path, withExtension: nil), let asset = try? GLTFAsset(url: url) else {
            NSLog("Modèle illisible : %@", path)
            return
        }
        let source = GLTFSCNSceneSource(asset: asset)
        for child in source.defaultScene?.rootNode.childNodes ?? [] { node.addChildNode(child) }
        for a in source.animations {
            a.animationPlayer.stop()
            players[a.name] = a.animationPlayer
        }
        var seen = Set<ObjectIdentifier>()
        node.enumerateHierarchy { n, _ in
            for m in n.geometry?.materials ?? [] where seen.insert(ObjectIdentifier(m)).inserted {
                named.append((m.name ?? "", m))
            }
        }
        apply(look)
    }

    /// Étalonnage « vieille bande » : presque noir et blanc, contrasté, un peu sombre. Fait dans le matériau,
    /// car les réglages de SCNCamera rendent opaque le fond transparent de la scène.
    func apply(_ look: Stage.Look) {
        let code = """
        #pragma body
        float alpha = max(_output.color.a, 0.0001);
        float3 c = _output.color.rgb / alpha;
        c = mix(float3(dot(c, float3(0.2126, 0.7152, 0.0722))), c, \(look.saturation)) * \(pow(2, look.exposure));
        c = 0.18 * pow(max(c, 0.0) / 0.18, float3(\(look.contrast)));
        _output.color.rgb = c * alpha;
        """
        for (_, m) in named { m.shaderModifiers = [.fragment: code] }
    }

    func setVisible(visible: Bool) { node.isHidden = !visible }
    func setPosition(x: Float, y: Float, z: Float) { node.simdPosition = SIMD3(x, y, z) }
    func setRotation(x: Float, y: Float, z: Float) { node.simdEulerAngles = SIMD3(x, y, z) * .pi / 180 }
    func setScale(x: Float, y: Float, z: Float) { node.simdScale = SIMD3(x, y, z) }

    func play(animation: String, speed: Float, loop: Bool) {
        guard let player = players[animation] else { return }
        if node.animationPlayer(forKey: animation) == nil { node.addAnimationPlayer(player, forKey: animation) }
        player.speed = CGFloat(speed)
        player.animation.repeatCount = loop ? .greatestFiniteMagnitude : 1
        player.animation.isRemovedOnCompletion = false
        player.play()
    }

    func stop(animation: String) { players[animation]?.stop() }

    func materials() -> [String] { named.map(\.name) }

    func setColor(material: String, r: Float, g: Float, b: Float, a: Float) {
        guard let space = CGColorSpace(name: CGColorSpace.linearSRGB),
              let color = CGColor(colorSpace: space, components: [CGFloat(r), CGFloat(g), CGFloat(b), CGFloat(a)]) else { return }
        for (name, m) in named where name == material {
            // Une texture est teintée, une couleur unie est remplacée.
            let plain = m.diffuse.contents == nil || m.diffuse.contents is UIColor
                || CFGetTypeID(m.diffuse.contents as CFTypeRef) == CGColor.typeID
            if plain { m.diffuse.contents = color } else { m.multiply.contents = color }
        }
    }
}
