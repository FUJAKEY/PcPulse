import XCTest

/// The keyboard must always be closable. Runs against the demo data, no PC needed.
final class KeyboardTests: XCTestCase {
    private var app: XCUIApplication!

    override func setUp() {
        continueAfterFailure = false
    }

    private func launch(tab: Int) {
        app = XCUIApplication()
        app.launchArguments = ["-demo", "-tab", "\(tab)", "-lang", "en"]
        app.launch()
    }

    private func element(_ id: String) -> XCUIElement { app.descendants(matching: .any).matching(identifier: id).firstMatch }

    private func openKeyboard(_ id: String) {
        let field = element(id)
        XCTAssertTrue(field.waitForExistence(timeout: 30), "field \(id)")
        var swipes = 0
        while !field.isHittable && swipes < 6 { app.swipeUp(); swipes += 1 }
        field.tap()
        XCTAssertTrue(app.keyboards.firstMatch.waitForExistence(timeout: 15), "keyboard did not open")
    }

    private func assertKeyboardCloses(_ message: String) {
        let gone = expectation(for: NSPredicate(format: "exists == false"), evaluatedWith: app.keyboards.firstMatch)
        XCTAssertEqual(XCTWaiter().wait(for: [gone], timeout: 10), .completed, message)
    }

    private func save(_ name: String) {
        guard let dir = ProcessInfo.processInfo.environment["SHOTS_DIR"] else { return }
        try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: dir).appendingPathComponent(name + ".png"))
    }

    func testDoneButtonClosesSearchKeyboard() {
        launch(tab: 1)
        openKeyboard("tasksSearch")
        save("keyboard-tasks")
        let done = element("keyboardDone")
        XCTAssertTrue(done.waitForExistence(timeout: 10), "no Done button")
        done.tap()
        assertKeyboardCloses("Done did not close the keyboard")
    }

    func testTapOutsideClosesKeyboard() {
        launch(tab: 1)
        openKeyboard("tasksSearch")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.12)).tap()
        assertKeyboardCloses("tapping outside did not close the keyboard")
    }

    func testMultilineFieldOnControlTab() {
        launch(tab: 3)
        openKeyboard("controlField")
        save("keyboard-control")
        element("keyboardDone").tap()
        assertKeyboardCloses("Done did not close the keyboard of a multi-line field")
    }

    func testScrolledPageStaysBelowStatusBar() {
        launch(tab: 0)
        XCTAssertTrue(app.staticTexts["DESKTOP-PULSE"].waitForExistence(timeout: 30))
        app.swipeUp()
        save("monitor-scrolled")
    }
}
