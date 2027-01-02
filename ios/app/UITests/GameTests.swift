import XCTest

/// Parcourt le jeu dans le simulateur et garde une image de chaque écran.
/// Joueur factice : aucun pseudo n'est créé sur le serveur, et les missions se jouent hors ligne.
final class GameTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() { continueAfterFailure = true }

    private func launch(player: Bool) {
        if player {
            app.launchArguments = ["-player.token", "test-simulateur", "-player.pseudo", "Simulateur",
                                   "-calibration.done", "YES", "-progress.notice", "YES"]
        }
        app.launch()
    }

    private func shot(_ name: String) {
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        a.name = name
        a.lifetime = .keepAlways
        add(a)
    }

    private func allow() {
        let board = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        for label in ["Allow While Using App", "Autoriser lorsque l’app est active", "Allow", "Autoriser", "OK"] {
            let b = board.buttons[label]
            if b.waitForExistence(timeout: 2) { b.tap(); return }
        }
    }

    private func element(_ text: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
    }

    private func tap(_ text: String, file: StaticString = #filePath, line: UInt = #line) {
        let e = element(text)
        XCTAssertTrue(e.waitForExistence(timeout: 10), "introuvable : \(text)", file: file, line: line)
        if e.exists { e.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }
    }

    func testPremierLancement() {
        launch(player: false)
        XCTAssertTrue(element("FOUND FOOTAGE").waitForExistence(timeout: 20))
        shot("1-pseudo")
    }

    func testEnquete() {
        launch(player: true)
        allow()
        sleep(15)
        shot("2-carte")
        tap("TEST")
        tap("Apparition maintenant")
        allow()
        XCTAssertTrue(element("CARNET").waitForExistence(timeout: 25), "la mission ne s'ouvre pas")
        sleep(2)
        shot("3-mission")
        tap("CAMÉSCOPE")
        for i in 10...29 { usleep(700_000); shot("4-camescope-\(i)") } // un tour complet : elle passe forcément dans le cadre
        tap("EMF")
        sleep(2)
        shot("5-emf")
        tap("THERMO")
        sleep(2)
        shot("6-thermo")
        tap("CARNET")
        sleep(1)
        shot("7-carnet")
        XCTAssertEqual(app.state, .runningForeground)
    }
}
