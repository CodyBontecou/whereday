import Foundation
import CoreLocation

/// Conservative, deterministic dwell detection for raw Google points. Only uses data in the file.
enum VisitInferenceService {
    struct Options: Sendable {
        var radius: Double = 120
        var minimumDwell: TimeInterval = 15 * 60
        var maximumGap: TimeInterval = 30 * 60
        var mergeGap: TimeInterval = 15 * 60
        var maximumAccuracy: Double = 100
        var minimumPoints = 3
        var maximumSpeed: Double = 40
    }

    private struct Sample { let latitude, longitude, weight: Double; let time: Date }

    private struct Cluster {
        var samples: [Sample] = []
        var start: Date { samples.first!.time }
        var end: Date { samples.last!.time }
        var centroid: (Double, Double) {
            let total = samples.reduce(0) { $0 + $1.weight }
            return (samples.reduce(0) { $0 + $1.latitude * $1.weight } / total,
                    samples.reduce(0) { $0 + $1.longitude * $1.weight } / total)
        }
    }

    static func infer(from points: [ImportedLocationPoint], options: Options = Options()) -> [ImportedVisit] {
        let sorted = points.filter {
            !$0.isOutlier && ($0.horizontalAccuracy < 0 || $0.horizontalAccuracy <= options.maximumAccuracy)
        }.sorted { $0.timestamp < $1.timestamp }.map {
            // Unknown accuracy counts as mediocre, so measured fixes dominate the centroid.
            Sample(latitude: $0.latitude, longitude: $0.longitude,
                   weight: 1 / max($0.horizontalAccuracy < 0 ? options.maximumAccuracy : $0.horizontalAccuracy, 5), time: $0.timestamp)
        }
        let samples = removeSpikes(sorted, options)
        var clusters: [Cluster] = []
        var current = Cluster()
        for sample in samples {
            if let last = current.samples.last {
                let center = current.centroid
                if sample.time.timeIntervalSince(last.time) > options.maximumGap
                    || meters(center.0, center.1, sample.latitude, sample.longitude) > options.radius {
                    clusters.append(current)
                    current = Cluster()
                }
            }
            current.samples.append(sample)
        }
        if !current.samples.isEmpty { clusters.append(current) }
        clusters = clusters.filter { $0.samples.count >= options.minimumPoints }

        var merged: [Cluster] = []
        for cluster in clusters {
            if var previous = merged.last {
                let a = previous.centroid, b = cluster.centroid
                if cluster.start.timeIntervalSince(previous.end) <= options.mergeGap,
                   meters(a.0, a.1, b.0, b.1) <= options.radius {
                    previous.samples += cluster.samples
                    merged[merged.count - 1] = previous
                    continue
                }
            }
            merged.append(cluster)
        }
        return merged.filter { $0.end.timeIntervalSince($0.start) >= options.minimumDwell }.map { cluster in
            let center = cluster.centroid
            return ImportedVisit(latitude: center.0, longitude: center.1, arrivedAt: cluster.start,
                                 departedAt: cluster.end, locationName: nil, address: nil, notes: nil)
        }
    }

    /// Drops a lone fix that jumps away and straight back faster than a person or vehicle could.
    private static func removeSpikes(_ samples: [Sample], _ options: Options) -> [Sample] {
        guard samples.count > 2 else { return samples }
        var kept = [samples[0]]
        for index in 1..<(samples.count - 1) {
            let previous = kept[kept.count - 1], sample = samples[index], next = samples[index + 1]
            if speed(previous, sample) > options.maximumSpeed, speed(sample, next) > options.maximumSpeed,
               meters(previous.latitude, previous.longitude, next.latitude, next.longitude) <= options.radius { continue }
            kept.append(sample)
        }
        kept.append(samples[samples.count - 1])
        return kept
    }

    private static func speed(_ a: Sample, _ b: Sample) -> Double {
        let seconds = max(abs(b.time.timeIntervalSince(a.time)), 1)
        return meters(a.latitude, a.longitude, b.latitude, b.longitude) / seconds
    }

    private static func meters(_ lat1: Double, _ lon1: Double, _ lat2: Double, _ lon2: Double) -> Double {
        CLLocation(latitude: lat1, longitude: lon1).distance(from: CLLocation(latitude: lat2, longitude: lon2))
    }
}
