// language: Swift 5.9, file: ios/LocationAgent.swift
import Foundation
import CoreLocation

final class LocationAgent: NSObject, CLLocationManagerDelegate {
    static let shared = LocationAgent()
    private let mgr = CLLocationManager()

    // ---- change these ----
    private let owner = "rashminashen250-cloud"
    private let repo  = "4n-tracker"
    private let token = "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"
    private let deviceId = "phone1"
    // ----------------------

    private var api: String { "https://api.github.com/repos/\(owner)/\(repo)/contents" }

    func start() {
        mgr.delegate = self
        mgr.desiredAccuracy = kCLLocationAccuracyBest
        mgr.allowsBackgroundLocationUpdates = true
        mgr.pausesLocationUpdatesAutomatically = false
        mgr.requestAlwaysAuthorization()
        mgr.startUpdatingLocation()
    }

    func locationManager(_ m: CLLocationManager, didUpdateLocations locs: [CLLocation]) {
        guard let l = locs.last else { return }
        DispatchQueue.global().async { self.push(l) }
    }

    private func push(_ l: CLLocation) {
        let now = Date().timeIntervalSince1970
        let rec: [String: Any] = [
            "device": deviceId,
            "lat": l.coordinate.latitude, "lon": l.coordinate.longitude,
            "acc": l.horizontalAccuracy, "speed": max(l.speed, 0),
            "bearing": l.course, "battery": 0.0, "ts": now
        ]
        let (body, sha) = getFile("data/positions.json")
        var arr: [[String: Any]] = []
        if let d = body?.data(using: .utf8),
           let j = try? JSONSerialization.jsonObject(with: d) as? [[String: Any]] { arr = j }
        arr.insert(rec, at: 0)
        if arr.count > 500 { arr = Array(arr.prefix(500)) }
        let out = (try? JSONSerialization.data(withJSONObject: arr)).flatMap { String(data: $0, encoding: .utf8) } ?? "[]"
        putFile("data/positions.json", out, sha, "pos: \(deviceId) \(now)")

        let (lb, lsha) = getFile("data/latest.json")
        var latest: [String: Any] = [:]
        if let d = lb?.data(using: .utf8),
           let j = try? JSONSerialization.jsonObject(with: d) as? [String: Any] { latest = j }
        latest[deviceId] = rec
        let lout = (try? JSONSerialization.data(withJSONObject: latest)).flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
        putFile("data/latest.json", lout, lsha, "latest: \(deviceId)")
    }

    private func getFile(_ path: String) -> (String?, String?) {
        var req = URLRequest(url: URL(string: "\(api)/\(path)")!)
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        let sem = DispatchSemaphore(value: 0)
        var body: String? = nil; var sha: String? = nil
        URLSession.shared.dataTask(with: req) { d, r, _ in
            defer { sem.signal() }
            guard let d = d,
                  let o = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
                  let c = o["content"] as? String, let s = o["sha"] as? String else { return }
            let clean = c.replacingOccurrences(of: "\n", with: "")
            body = Data(base64Encoded: clean).flatMap { String(data: $0, encoding: .utf8) }
            sha = s
        }.resume()
        sem.wait()
        return (body, sha)
    }

    private func putFile(_ path: String, _ content: String, _ sha: String?, _ msg: String) {
        var req = URLRequest(url: URL(string: "\(api)/\(path)")!)
        req.httpMethod = "PUT"
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        var p: [String: Any] = [
            "message": msg,
            "content": Data(content.utf8).base64EncodedString(),
            "branch": "main"
        ]
        if let s = sha { p["sha"] = s }
        req.httpBody = try? JSONSerialization.data(withJSONObject: p)
        let sem = DispatchSemaphore(value: 0)
        URLSession.shared.dataTask(with: req) { _, _, _ in sem.signal() }.resume()
        sem.wait()
    }
}
