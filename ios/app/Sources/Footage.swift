import CoreVideo
import Foundation
import QuartzCore

/// Image « caméscope pourri » : basse définition, verdâtre, bruitée, avec des défauts de bande.
/// Même recette que FootageSurface (FootageCamera.kt) sur Android.
final class Footage {
    static let width = 240
    static let height = 320

    private let lock = NSLock()
    private var _glitch: Float = 0
    private var _clean = false
    var glitch: Float {
        get { lock.withLock { _glitch } }
        set { lock.withLock { _glitch = newValue } }
    }
    var clean: Bool {
        get { lock.withLock { _clean } }
        set { lock.withLock { _clean = newValue } }
    }

    private var seed: UInt32 = 0x2545_F491
    private var frame = 0
    private var rollOffset = 0
    private var lastJump = 0
    private var lastDraw = 0.0

    private func rnd() -> UInt32 {
        seed ^= seed << 13
        seed ^= seed >> 17
        seed ^= seed << 5
        return seed
    }

    private func rnd(_ n: Int) -> Int { Int(rnd() & 0x7fff_ffff) % n }

    /// nil si l'image est à sauter : environ 15 images par seconde, la saccade fait partie du charme.
    func render(_ image: CVPixelBuffer) -> CGImage? {
        let now = CACurrentMediaTime()
        guard now - lastDraw >= 0.066 else { return nil }
        CVPixelBufferLockBaseAddress(image, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(image, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddressOfPlane(image, 0) else { return nil }
        lastDraw = now
        return render(luma: base.assumingMemoryBound(to: UInt8.self),
                      width: CVPixelBufferGetWidthOfPlane(image, 0),
                      height: CVPixelBufferGetHeightOfPlane(image, 0),
                      stride: CVPixelBufferGetBytesPerRowOfPlane(image, 0))
    }

    func render(luma: UnsafePointer<UInt8>, width iw: Int, height ih: Int, stride: Int) -> CGImage? {
        let ow = Self.width, oh = Self.height
        let g = glitch, clean = clean
        var pixels = [UInt32](repeating: 0, count: ow * oh)
        frame += 1

        // Zone qui défile et décale les lignes, parfois un « roulement » vertical.
        let band = (frame * 7) % (oh + 60) - 30
        if !clean {
            if rollOffset == 0 && rnd(120) == 0 { rollOffset = oh / 3 }
            // Sauts d'image espacés d'au moins 0,4 s : jamais plus de 3 par seconde.
            if g > 0.5 && frame - lastJump >= 6 && rnd(4) == 0 {
                rollOffset = rnd(oh)
                lastJump = frame
            }
        }
        let roll = clean ? 0 : rollOffset
        rollOffset = Int(Float(rollOffset) * 0.6)

        for y in 0..<oh {
            let row = luma + ((y + roll) % oh) * ih / oh * stride
            let inBand = !clean && abs(y - band) < 6
            var shift = inBand ? rnd(9) - 2 : 0
            if !clean && g > 0 && rnd(100) < Int(g * 40) { shift += rnd(40) - 20 }
            for x in 0..<ow {
                let sx = ((x + shift) % ow + ow) % ow
                var v = Int(row[sx * iw / ow])
                if clean {
                    pixels[y * ow + x] = pack(v, v, v)
                    continue
                }
                v = Int(Float(v - 20) * 1.3) + (inBand ? 40 : 0) + Int(Int32(bitPattern: rnd()) >> 26) // contraste + grain
                if g > 0.7 && rnd() & 7 == 0 { v = 255 - v }
                v = min(max(v, 0), 255)
                pixels[y * ow + x] = pack(v * 78 / 100, v * 95 / 100, v * 72 / 100)
            }
        }
        let data = pixels.withUnsafeBytes { Data($0) }
        guard let provider = CGDataProvider(data: data as CFData) else { return nil }
        return CGImage(width: ow, height: oh, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: ow * 4,
                       space: CGColorSpaceCreateDeviceRGB(),
                       bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.noneSkipFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue),
                       provider: provider, decode: nil, shouldInterpolate: false, intent: .defaultIntent)
    }

    private func pack(_ r: Int, _ g: Int, _ b: Int) -> UInt32 {
        0xff00_0000 | UInt32(r) << 16 | UInt32(g) << 8 | UInt32(b)
    }
}
