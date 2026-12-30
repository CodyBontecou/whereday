import Foundation
import CoreLocation

/// Pure distance maths for Mileage Mode. Works on plain samples so it needs no SwiftData or GPS.
enum MileageDistanceCalculator {
    struct Sample: Equatable {
        var latitude: Double
        var longitude: Double
        var timestamp: Date
        var horizontalAccuracy: Double

        init(latitude: Double, longitude: Double, timestamp: Date, horizontalAccuracy: Double = 5) {
            self.latitude = latitude
            self.longitude = longitude
            self.timestamp = timestamp
            self.horizontalAccuracy = horizontalAccuracy
        }

        init(_ point: LocationPoint) {
            self.init(latitude: point.latitude, longitude: point.longitude,
                      timestamp: point.timestamp, horizontalAccuracy: point.horizontalAccuracy)
        }

        fileprivate var location: CLLocation { CLLocation(latitude: latitude, longitude: longitude) }
    }

    struct Configuration: Equatable {
        /// Fixes less accurate than this (metres), or with a negative (invalid) accuracy, are ignored.
        var maxHorizontalAccuracy: Double = 100
        /// A jump implying a faster speed than this (m/s, about 156 mph) is treated as a GPS outlier.
        var maxSpeed: Double = 70
        /// Silence longer than this (seconds) is a gap: the straight line across it is not counted.
        var maxGap: TimeInterval = 600
        static let `default` = Configuration()
    }

    struct Result: Equatable {
        /// Sum of straight lines between every consecutive sample in time order.
        var rawDistanceMeters: Double
        /// Distance after dropping poor-accuracy fixes, impossible jumps and gaps.
        var distanceMeters: Double
        var usedPointCount: Int
        var droppedPointCount: Int
        var gapCount: Int
    }

    static func calculate(_ samples: [Sample], configuration: Configuration = .default) -> Result {
        let ordered = samples.sorted { $0.timestamp < $1.timestamp }

        var raw = 0.0
        for (a, b) in zip(ordered, ordered.dropFirst()) {
            raw += a.location.distance(from: b.location)
        }

        var filtered = 0.0
        var used = 0
        var dropped = 0
        var gaps = 0
        var previous: Sample?

        for sample in ordered {
            guard sample.horizontalAccuracy >= 0, sample.horizontalAccuracy <= configuration.maxHorizontalAccuracy else {
                dropped += 1
                continue
            }
            guard let last = previous else {
                previous = sample
                used += 1
                continue
            }
            let dt = sample.timestamp.timeIntervalSince(last.timestamp)
            let d = last.location.distance(from: sample.location)
            if dt > configuration.maxGap {
                gaps += 1
                previous = sample
                used += 1
                continue
            }
            // Same-instant fixes can't have travelled; a jump too fast for a road vehicle is noise.
            if dt <= 0 ? d > 0 : d / dt > configuration.maxSpeed {
                dropped += 1
                continue
            }
            filtered += d
            previous = sample
            used += 1
        }

        return Result(rawDistanceMeters: raw, distanceMeters: filtered,
                      usedPointCount: used, droppedPointCount: dropped, gapCount: gaps)
    }
}
