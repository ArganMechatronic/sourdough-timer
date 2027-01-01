import Foundation
import CoreLocation
import CrumbCore

struct OpenMeteoWeatherReading: Sendable {
    let outdoorTempC: Double
    let estimatedKitchenTempC: Double
    let forecastPoints: [HourlyTempForecast]
}

@MainActor
final class AmbientTempService: NSObject, CLLocationManagerDelegate {
    private let locationManager = CLLocationManager()
    private var locationContinuation: CheckedContinuation<CLLocation?, Never>?
    private var authContinuation: CheckedContinuation<CLAuthorizationStatus, Never>?

    override init() {
        super.init()
        locationManager.delegate = self
        locationManager.desiredAccuracy = kCLLocationAccuracyKilometer
    }

    func fetchLocalKitchenForecast() async -> OpenMeteoWeatherReading? {
        guard let location = await requestCoarseLocation() else {
            return nil
        }
        return await Self.fetchOpenMeteoWeather(
            latitude: location.coordinate.latitude,
            longitude: location.coordinate.longitude
        )
    }

    private func requestCoarseLocation() async -> CLLocation? {
        var status = locationManager.authorizationStatus
        if status == .notDetermined {
            status = await withCheckedContinuation { cont in
                self.authContinuation?.resume(returning: self.locationManager.authorizationStatus)
                self.authContinuation = cont
                self.locationManager.requestWhenInUseAuthorization()
            }
        }
        guard status == .authorizedWhenInUse || status == .authorizedAlways else {
            return nil
        }
        if let cached = locationManager.location,
           abs(cached.timestamp.timeIntervalSinceNow) < 1800 {
            return cached
        }
        return await withCheckedContinuation { cont in
            self.locationContinuation?.resume(returning: nil)
            self.locationContinuation = cont
            locationManager.requestLocation()
        }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        Task { @MainActor in
            guard status != .notDetermined else { return }
            authContinuation?.resume(returning: status)
            authContinuation = nil
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        Task { @MainActor in
            locationContinuation?.resume(returning: locations.last)
            locationContinuation = nil
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in
            locationContinuation?.resume(returning: nil)
            locationContinuation = nil
        }
    }

    nonisolated static func fetchOpenMeteoWeather(latitude: Double, longitude: Double) async -> OpenMeteoWeatherReading? {
        let urlStr = String(
            format: "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m&hourly=temperature_2m&forecast_hours=12&timeformat=unixtime",
            locale: Locale(identifier: "en_US_POSIX"),
            latitude,
            longitude
        )
        guard let url = URL(string: urlStr) else { return nil }
        do {
            let (data, response) = try await URLSession.shared.data(from: url)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                return nil
            }
            return parseOpenMeteoResponse(data)
        } catch {
            return nil
        }
    }

    nonisolated static func parseOpenMeteoResponse(_ data: Data) -> OpenMeteoWeatherReading? {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let current = root["current"] as? [String: Any],
              let outdoor = current["temperature_2m"] as? Double,
              outdoor.isFinite else {
            return nil
        }
        let kitchenTemp = ScalingCalculator.estimateKitchenTempFromOutdoor(outdoor)

        var forecasts: [HourlyTempForecast] = []
        if let hourly = root["hourly"] as? [String: Any],
           let times = hourly["time"] as? [Double],
           let temps = hourly["temperature_2m"] as? [Double] {
            for (epochSec, tempC) in zip(times, temps) where tempC.isFinite {
                forecasts.append(
                    HourlyTempForecast(
                        epochMs: Int64(epochSec * 1000.0),
                        kitchenTempC: ScalingCalculator.estimateKitchenTempFromOutdoor(tempC)
                    )
                )
            }
        }

        return OpenMeteoWeatherReading(
            outdoorTempC: outdoor,
            estimatedKitchenTempC: kitchenTemp,
            forecastPoints: forecasts
        )
    }
}
