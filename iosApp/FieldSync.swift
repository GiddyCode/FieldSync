import CoreLocation
import Shared
import SwiftUI

let purple = Color(red: 0.44, green: 0.13, blue: 0.92)
let categories = ["All categories", "Cleaning", "Repairs", "Electrical", "Plumbing"]

final class Model: NSObject, ObservableObject, CLLocationManagerDelegate {
  let engine = AppleKt.iosField()
  let manager = CLLocationManager()
  @Published var position: CLLocationCoordinate2D?
  override init() {
    super.init()
    engine.notify = { [weak self] in self?.objectWillChange.send() }
    manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
    manager.delegate = self
  }
  func locate() {
    if manager.authorizationStatus == .notDetermined {
      manager.requestWhenInUseAuthorization()
    } else if manager.authorizationStatus == .authorizedWhenInUse {
      manager.requestLocation()
    }
  }
  func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
    if manager.authorizationStatus == .authorizedWhenInUse {
      manager.requestLocation()
    } else {
      position = nil
    }
  }
  func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
    position = locations.last?.coordinate
  }
  func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
    position = nil
  }
  func rows(_ q: String = "", _ c: String = categories[0], _ sort: Bool = true) -> [Shared.Row] {
    engine.list(
      q: q, c: c, lat: sort ? position?.latitude ?? .nan : .nan, lon: position?.longitude ?? .nan)
  }
}

@main struct FieldSyncApp: App {
  @StateObject var model = Model()
  var body: some Scene { WindowGroup { Home().environmentObject(model).tint(purple) } }
}
struct Home: View {
  @EnvironmentObject var model: Model
  @Environment(\.scenePhase) var phase
  @State var query = ""
  @State var category = categories[0]
  @State var browse = false
  @State var nearest = true
  @State var selected: Int32?
  @State var choice: Bool?
  var body: some View {
    let rows = model.rows()
    ScrollView {
      VStack(alignment: .leading, spacing: 20) {
        HStack {
          if browse || selected != nil {
            Button("Back", systemImage: "chevron.left") {
              if selected != nil {
                selected = nil
                choice = nil
              } else {
                browse = false
                query = ""
                category = categories[0]
              }
            }.labelStyle(.iconOnly).frame(width: 40, height: 44).background(
              .quaternary, in: Circle())
          } else {
            Image(systemName: "arrow.triangle.2.circlepath").foregroundStyle(purple).font(
              .title.bold())
          }
          Text(selected != nil ? "Job details" : browse ? "My jobs" : "FieldSync").font(
            .title2.bold())
          Spacer()
          Button {
            model.engine.sync()
          } label: {
            Label(
              model.engine.connection,
              systemImage: model.engine.connection == "Online" ? "checkmark.icloud" : "icloud"
            )
            .font(.caption.bold()).padding(10).background(.orange.opacity(0.12), in: Capsule())
          }.foregroundStyle(.brown)
        }
        if let row = rows.first(where: { $0.job.id == selected }) {
          detail(row)
        } else {
          if !browse { Text("My work").font(.title.bold()) }
          HStack {
            Image(systemName: "magnifyingglass")
            TextField("Search my jobs", text: $query).onChange(of: query) { _, q in
              if !q.isEmpty { browse = true }
            }
          }.padding().background(.quaternary, in: RoundedRectangle(cornerRadius: 16))
          if browse { list } else { dashboard(rows) }
          if rows.isEmpty {
            Text(
              model.engine.connection == "Online"
                ? "No assigned jobs" : "Connect to load your first assignments")
          }
        }
      }.padding(20)
    }.scrollDismissesKeyboard(.interactively)
      .task(id: phase) {
        guard phase == .active else { return }
        while !Task.isCancelled {
          model.engine.sync()
          try? await Task.sleep(for: .seconds(8))
        }
      }
  }
  @ViewBuilder func dashboard(_ rows: [Shared.Row]) -> some View {
    Text("Categories").font(.title2.bold())
    HStack {
      ForEach(1...4, id: \.self) { i in
        Button {
          category = categories[i]
          browse = true
        } label: {
          VStack {
            let tint: [Color] = [purple, .pink, .orange, .blue]
            Image(systemName: ["sparkles", "wrench.fill", "bolt.fill", "drop.fill"][i - 1]).font(
              .title2
            )
            .frame(width: 62, height: 62).foregroundStyle(tint[i - 1]).background(
              tint[i - 1].opacity(0.12), in: RoundedRectangle(cornerRadius: 17))
            Text(categories[i]).font(.footnote).foregroundStyle(.primary)
          }.frame(maxWidth: .infinity)
        }.buttonStyle(.plain).accessibilityLabel(categories[i])
      }
    }
    HStack {
      Text(model.position == nil ? "Assigned jobs" : "Nearby jobs").font(.title2.bold())
      Spacer()
      Button("See all") { browse = true }
    }
    if model.position == nil {
      Button("Use location for nearby jobs") { model.locate() }
    } else {
      Text("Based on last known location").font(.caption).foregroundStyle(.secondary)
    }
    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 14) {
      ForEach(Array(rows.filter { $0.status == "Assigned" }.prefix(2)), id: \.job.id) { r in
        Button {
          selected = r.job.id
        } label: {
          VStack(alignment: .leading) {
            photo(r, 144)
            Text(r.job.title).bold()
            Label(distance(r), systemImage: "mappin").foregroundStyle(.secondary).font(.subheadline)
          }
        }.buttonStyle(.plain)
      }
    }
    let active = rows.filter { $0.pending || $0.status == "In progress" }
    if !active.isEmpty { Text("In progress & pending").font(.title3.bold()) }
    ForEach(active, id: \.job.id) { line($0) }
  }
  var list: some View {
    let results = model.rows(query, category, nearest)
    return VStack(alignment: .leading, spacing: 18) {
      ScrollView(.horizontal, showsIndicators: false) {
        HStack {
          ForEach(categories, id: \.self) { c in
            Button(c) { category = c }.padding(12).foregroundStyle(
              category == c ? Color.white : Color.primary
            )
            .background(category == c ? purple : Color.gray.opacity(0.1), in: Capsule())
          }
        }
      }
      HStack {
        Text("\(results.count) jobs").bold()
        Spacer()
        if model.position != nil {
          Button(nearest ? "Nearest first ✓" : "Sort by distance") { nearest.toggle() }
        }
      }
      if results.isEmpty { Text("No matching jobs") }
      ForEach(results, id: \.job.id) { line($0) }
    }
  }
  func distance(_ r: Shared.Row) -> String {
    r.km < 0 ? r.job.site : String(format: "%.1f km", r.km)
  }
  func photo(_ r: Shared.Row, _ height: CGFloat) -> some View {
    Color.gray.opacity(0.1).frame(height: height).overlay {
      Image("job\(r.job.id).jpg").resizable().scaledToFill()
    }.clipShape(RoundedRectangle(cornerRadius: 16))
  }
  func line(_ r: Shared.Row) -> some View {
    Button {
      selected = r.job.id
    } label: {
      HStack {
        photo(r, 74).frame(width: 82)
        VStack(alignment: .leading, spacing: 5) {
          Text(r.job.title).bold()
          Text(r.job.site).foregroundStyle(.secondary)
          if r.pending {
            Text(r.remote == nil ? "Sync pending" : "Review conflict").font(.caption)
              .foregroundStyle(.brown)
          }
        }
        Spacer()
        if r.km >= 0 { Text(distance(r)).font(.caption) }
        Image(systemName: "chevron.right").foregroundStyle(.secondary)
      }
    }.buttonStyle(.plain)
  }
  @ViewBuilder func detail(_ row: Shared.Row) -> some View {
    photo(row, 196)
    Text(row.job.category).bold().foregroundStyle(purple)
    Text(row.job.title).font(.title.bold())
    Label(row.job.site, systemImage: "mappin").foregroundStyle(.secondary)
    Divider()
    if let remote = row.remote {
      Text("Two updates").font(.title2.bold())
      Text("Choose which status to keep.")
      option("On this phone · " + row.status, choice == true) { choice = true }
      option("On the server · " + remote, choice == false) { choice = false }
      Button("Confirm choice") {
        model.engine.resolve(id: row.job.id, local: choice == true)
        choice = nil
      }.buttonStyle(.borderedProminent).disabled(choice == nil)
      Button("Decide later") {
        selected = nil
        choice = nil
      }
    } else {
      Text("Work status").font(.title2.bold())
      ForEach(FieldKt.statuses, id: \.self) { s in
        option(s, row.status == s) { model.engine.change(id: row.job.id, status: s) }
      }
      Label(
        row.pending ? "Saved on this phone · Sync pending" : "Available offline",
        systemImage: "checkmark.icloud"
      ).foregroundStyle(purple).padding().background(
        purple.opacity(0.08), in: RoundedRectangle(cornerRadius: 16))
    }
  }
  func option(_ label: String, _ checked: Bool, _ action: @escaping () -> Void) -> some View {
    Button(action: action) {
      HStack {
        Text(label).foregroundStyle(Color.primary)
        Spacer()
        Image(systemName: checked ? "largecircle.fill.circle" : "circle")
      }
      .padding().background(
        purple.opacity(checked ? 0.09 : 0.03), in: RoundedRectangle(cornerRadius: 14))
    }
  }
}
