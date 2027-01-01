import XCTest

final class FieldSyncTests: XCTestCase {
  func testBrowse() {
    let app = XCUIApplication()
    app.launch()
    XCTAssertTrue(app.buttons["Repairs"].waitForExistence(timeout: 10))
    app.buttons["Repairs"].tap()
    XCTAssertTrue(app.staticTexts["My jobs"].waitForExistence(timeout: 5))
  }
  #if RECOVERY

  func testOfflineRestart() throws {
    let app = XCUIApplication()
    app.launch()
    let offline = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Offline'")).firstMatch
    XCTAssertTrue(offline.waitForExistence(timeout: 20))
    app.buttons["See all"].tap()
    let order = app.buttons.containing(NSPredicate(format: "label CONTAINS 'AC repair'")).firstMatch
    XCTAssertTrue(order.waitForExistence(timeout: 10))
    order.tap()
    let status = app.buttons.containing(NSPredicate(format: "label CONTAINS 'In progress'")).firstMatch
    XCTAssertTrue(status.waitForExistence(timeout: 10))
    if !status.isHittable { app.swipeUp() }
    status.tap()
    app.terminate()
    app.launch()
    let saved = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Sync pending' AND label CONTAINS 'AC repair'")).firstMatch
    XCTAssertTrue(saved.waitForExistence(timeout: 15))
  }
  #endif
}
