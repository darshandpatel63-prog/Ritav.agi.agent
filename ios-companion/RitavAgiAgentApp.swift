import SwiftUI

@main
struct RitavAgiAgentApp: App {
    var body: some Scene {
        WindowGroup {
            RitavIosWorkspaceView()
                .preferredColorScheme(nil) // Auto-syncs with iOS System Day/Night
        }
    }
}

struct RitavIosWorkspaceView: View {
    @AppStorage("ritav_gemini_key") private var apiKey: String = ""
    @AppStorage("ritav_model_id") private var modelId: String = "gemini-3-flash-preview"
    @AppStorage("ritav_desktop_url") private var desktopUrl: String = "http://192.168.1.10:7742"
    @AppStorage("ritav_desktop_token") private var desktopToken: String = ""

    @State private var prompt: String = ""
    @State private var responseText: String = "Welcome to Ritav Agi-Agent for iOS! Add your Gemini API key or pair your Windows/macOS/Linux Desktop Bridge to control all devices from iPhone & iPad."
    @State private var isBusy: Bool = false
    @State private var showSettings: Bool = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Live Agent Output")
                            .font(.caption.bold())
                            .foregroundStyle(.teal)
                        Text(responseText)
                            .font(.body)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding()
                            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 16))
                    }
                    .padding()
                }

                HStack(spacing: 8) {
                    TextField("Ask Ritav or control Windows/macOS/Linux...", text: $prompt)
                        .textFieldStyle(.roundedBorder)
                    Button {
                        Task { await sendPrompt() }
                    } label: {
                        Image(systemName: isBusy ? "hourglass" : "paperplane.fill")
                            .padding(10)
                            .background(.teal, in: Circle())
                            .foregroundStyle(.black)
                    }
                    .disabled(prompt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || isBusy)
                }
                .padding(.horizontal)
                .padding(.bottom, 10)
            }
            .navigationTitle("Ritav Agi-Agent")
            .toolbar {
                Button {
                    showSettings = true
                } label: {
                    Image(systemName: "gearshape.fill")
                }
            }
            .sheet(isPresented: $showSettings) {
                NavigationStack {
                    Form {
                        Section("Google Gemini API (BYOK)") {
                            SecureField("API Key (AIza...)", text: $apiKey)
                            TextField("Model ID", text: $modelId)
                        }
                        Section("Paired Desktop Bridge (Windows / macOS / Linux)") {
                            TextField("LAN URL (http://192.168.1.10:7742)", text: $desktopUrl)
                            TextField("Pairing Token (X-Ritav-Token)", text: $desktopToken)
                            Button("Ping Desktop OS") {
                                Task { await pingDesktop() }
                            }
                        }
                    }
                    .navigationTitle("Ritav iOS Settings")
                    .toolbar {
                        Button("Done") { showSettings = false }
                    }
                }
            }
        }
    }

    private func pingDesktop() async {
        guard let url = URL(string: "\(desktopUrl.trimmingCharacters(in: .whitespacesAndNewlines))/api/health") else {
            responseText = "Invalid Desktop URL."
            return
        }
        var req = URLRequest(url: url)
        req.setValue(desktopToken, forHTTPHeaderField: "X-Ritav-Token")
        do {
            let (data, _) = try await URLSession.shared.data(for: req)
            responseText = "Desktop Bridge Connected:\n" + (String(data: data, encoding: .utf8) ?? "OK")
        } catch {
            responseText = "Could not reach Desktop Bridge: \(error.localizedDescription)"
        }
    }

    private func sendPrompt() async {
        let query = prompt.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else { return }
        prompt = ""
        isBusy = true
        defer { isBusy = false }

        if apiKey.isEmpty {
            responseText = "Please add your Gemini API key in Settings (gear icon) to get live AI responses."
            return
        }
        let endpoint = "https://generativelanguage.googleapis.com/v1beta/models/\(modelId):generateContent"
        guard let url = URL(string: endpoint) else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(apiKey, forHTTPHeaderField: "x-goog-api-key")
        let payload: [String: Any] = [
            "contents": [["role": "user", "parts": [["text": query]]]]
        ]
        req.httpBody = try? JSONSerialization.data(withJSONObject: payload)
        do {
            let (data, _) = try await URLSession.shared.data(for: req)
            if let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               let candidates = json["candidates"] as? [[String: Any]],
               let content = candidates.first?["content"] as? [String: Any],
               let parts = content["parts"] as? [[String: Any]],
               let text = parts.first?["text"] as? String {
                responseText = text
            } else {
                responseText = String(data: data, encoding: .utf8) ?? "No reply returned."
            }
        } catch {
            responseText = "API Error: \(error.localizedDescription)"
        }
    }
}
