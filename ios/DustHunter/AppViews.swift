import Charts
import SwiftUI

private enum AppPalette {
    static let background = Color(red: 0.055, green: 0.075, blue: 0.068)
    static let panel = Color(red: 0.105, green: 0.14, blue: 0.125)
    static let accent = Color(red: 0.77, green: 0.94, blue: 0.30)
    static let muted = Color(red: 0.65, green: 0.72, blue: 0.67)
    static let danger = Color(red: 0.94, green: 0.31, blue: 0.24)
}

struct ConnectionView: View {
    @ObservedObject var store: DashboardStore
    @State private var serverURL = "http://192.168.137.1:8000"
    @State private var username = "dusthunter"
    @State private var password = ""

    var body: some View {
        ZStack {
            AppPalette.background.ignoresSafeArea()
            VStack(alignment: .leading, spacing: 22) {
                VStack(alignment: .leading, spacing: 8) {
                    Image(systemName: "wind")
                        .font(.system(size: 30, weight: .semibold))
                        .foregroundStyle(AppPalette.accent)
                    Text("Dust Hunter")
                        .font(.system(size: 34, weight: .bold, design: .rounded))
                    Text("Connect to your robot dashboard")
                        .foregroundStyle(AppPalette.muted)
                }

                VStack(spacing: 14) {
                    TextField("Server URL", text: $serverURL)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    TextField("Username", text: $username)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("Dashboard password", text: $password)
                }
                .padding(16)
                .background(AppPalette.panel, in: RoundedRectangle(cornerRadius: 8))

                if let error = store.errorMessage {
                    Text(error).font(.footnote).foregroundStyle(.red)
                }

                Button {
                    Task { await store.connect(serverURL: serverURL, username: username, password: password) }
                } label: {
                    Label("Connect", systemImage: "arrow.right.circle.fill")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                }
                .buttonStyle(.borderedProminent)
                .tint(AppPalette.accent)
                .foregroundStyle(AppPalette.background)

                Text("Use your laptop or Raspberry Pi URL on local Wi-Fi. The password is saved in iOS Keychain.")
                    .font(.footnote)
                    .foregroundStyle(AppPalette.muted)
                Spacer()
            }
            .padding(24)
        }
        .onAppear {
            if !store.savedServerURL.isEmpty { serverURL = store.savedServerURL }
            username = store.savedUsername
        }
    }
}

struct DashboardView: View {
    @ObservedObject var store: DashboardStore
    @State private var thresholdDraft = 50.0

    private var status: RobotStatus? { store.status }
    private var stateLabel: String {
        guard let status else { return "Connecting" }
        return status.online ? status.state.replacingOccurrences(of: "_", with: " ") : "OFFLINE"
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    statusHeader
                    airPanel
                    commandPanel
                    settingsPanel
                    readingsPanel
                    if let message = store.actionMessage {
                        Text(message).font(.footnote).foregroundStyle(AppPalette.muted)
                    }
                    if let error = store.errorMessage {
                        Text(error).font(.footnote).foregroundStyle(.red)
                    }
                }
                .padding(16)
            }
            .background(AppPalette.background)
            .navigationTitle("Dust Hunter")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        store.signOut()
                    } label: {
                        Image(systemName: "gearshape")
                    }
                    .accessibilityLabel("Connection settings")
                }
            }
            .task {
                while !Task.isCancelled && store.isConnected {
                    await store.refresh()
                    try? await Task.sleep(nanoseconds: 1_000_000_000)
                }
            }
        }
        .tint(AppPalette.accent)
        .onChange(of: status?.threshold) { _, newValue in
            if let newValue { thresholdDraft = Double(newValue) }
        }
    }

    private var statusHeader: some View {
        HStack {
            VStack(alignment: .leading, spacing: 5) {
                Text("ROBOT STATUS")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(AppPalette.muted)
                Text(stateLabel.capitalized)
                    .font(.title2.weight(.bold))
            }
            Spacer()
            Circle()
                .fill(status?.online == true ? AppPalette.accent : AppPalette.danger)
                .frame(width: 11, height: 11)
            Text(status?.online == true ? "ONLINE" : "OFFLINE")
                .font(.caption.weight(.bold))
                .foregroundStyle(status?.online == true ? AppPalette.accent : AppPalette.danger)
        }
        .padding(16)
        .background(AppPalette.panel, in: RoundedRectangle(cornerRadius: 8))
    }

    private var airPanel: some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 5) {
                Text("AIR QUALITY")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(AppPalette.muted)
                Text(status?.lastReading?.level ?? "No reading")
                    .font(.title3.weight(.bold))
                if let reading = status?.lastReading {
                    Text("Measured \(reading.date.formatted(date: .omitted, time: .shortened))")
                        .font(.footnote)
                        .foregroundStyle(AppPalette.muted)
                }
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 0) {
                Text("\(status?.lastReading?.dust ?? 0)")
                    .font(.system(size: 50, weight: .bold, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(AppPalette.accent)
                Text("DUST / 100")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(AppPalette.muted)
            }
        }
        .padding(18)
        .background(AppPalette.panel, in: RoundedRectangle(cornerRadius: 8))
    }

    private var commandPanel: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("ROBOT CONTROLS")
                .font(.caption.weight(.bold))
                .foregroundStyle(AppPalette.muted)
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                commandButton("SCAN", title: "Start scan", symbol: "dot.radiowaves.left.and.right")
                commandButton("CLEAN", title: "Clean now", symbol: "sparkles")
                commandButton("HOME", title: "Go home", symbol: "house")
                commandButton("STOP", title: "Stop", symbol: "stop.fill", destructive: true)
            }
        }
        .padding(16)
        .background(AppPalette.panel, in: RoundedRectangle(cornerRadius: 8))
    }

    private func commandButton(_ name: String, title: String, symbol: String, destructive: Bool = false) -> some View {
        Button {
            Task { await store.sendCommand(name) }
        } label: {
            Label(title, systemImage: symbol)
                .font(.subheadline.weight(.semibold))
                .frame(maxWidth: .infinity, minHeight: 48)
        }
        .buttonStyle(.borderedProminent)
        .tint(destructive ? AppPalette.danger : AppPalette.background)
        .disabled(!destructive && (status?.online != true || status?.busy == true))
    }

    private var settingsPanel: some View {
        VStack(alignment: .leading, spacing: 12) {
            Toggle("Auto mode", isOn: Binding(
                get: { status?.autoMode ?? false },
                set: { value in Task { await store.setAutoMode(value) } }
            ))
            .tint(AppPalette.accent)

            HStack {
                Text("Alert threshold")
                Spacer()
                Text("\(Int(thresholdDraft))")
                    .fontWeight(.bold)
                    .monospacedDigit()
            }
            Slider(value: $thresholdDraft, in: 10...90, step: 1) { editing in
                if !editing { Task { await store.setThreshold(Int(thresholdDraft)) } }
            }
            Text("Automatic cleaning starts after 3 high readings.")
                .font(.footnote)
                .foregroundStyle(AppPalette.muted)
        }
        .padding(16)
        .background(AppPalette.panel, in: RoundedRectangle(cornerRadius: 8))
    }

    @ViewBuilder
    private var readingsPanel: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("DUST HISTORY")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(AppPalette.muted)
                Spacer()
                Text("2 HOURS")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(AppPalette.muted)
            }
            if let readings = status?.readings, !readings.isEmpty {
                Chart {
                    ForEach(readings.indices, id: \.self) { index in
                        let reading = readings[index]
                        LineMark(
                            x: .value("Time", reading.date),
                            y: .value("Dust", reading.dust)
                        )
                        .foregroundStyle(AppPalette.accent)
                        PointMark(
                            x: .value("Time", reading.date),
                            y: .value("Dust", reading.dust)
                        )
                        .foregroundStyle(AppPalette.accent)
                    }
                }
                .chartYScale(domain: 0...100)
                .chartYAxis { AxisMarks(position: .leading) }
                .frame(height: 150)
            } else {
                Text("No readings yet")
                    .font(.footnote)
                    .foregroundStyle(AppPalette.muted)
                    .frame(maxWidth: .infinity, minHeight: 80)
            }
        }
        .padding(16)
        .background(AppPalette.panel, in: RoundedRectangle(cornerRadius: 8))
    }
}