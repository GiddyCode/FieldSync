import XCTest

final class FieldSyncTests: XCTestCase {
  func testBrowse() {
    let app = XCUIApplication()
    app.launch()
    XCTAssertTrue(app.buttons["Repairs"].waitForExistence(timeout: 10))
    app.buttons["Repairs"].tap()
    XCTAssertTrue(app.staticTexts["My jobs"].waitForExistence(timeout: 5))
  }
}
