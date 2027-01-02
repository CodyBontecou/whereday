import CoreLocation
import Foundation

/// When a stay counts as a visit. The iPhone's stationary rule uses the same dwell time.
enum WatchStayRules {
    /// Least time spent in one place before it is a visit.
    static let minimumStay: TimeInterval = 5 * 60
    /// Moving this far from a stay's start ends it; GPS jitter inside it does not.
    static let radius: Double = 100
    /// Points this close together count as one place while a stay is still being confirmed,
    /// which keeps the arrival time near the moment the wearer actually stopped.
    static let settleRadius: Double = 50
}

struct WatchLocationSyncState: Codable {
    var deviceID: UUID
    var nextSequence: Int = 1
    var sessions: [WatchLocationSyncSession] = []
    var points: [WatchLocationSyncPoint] = []
    var visits: [WatchLocationSyncVisit] = []
    var activeSessionID: UUID?
    var pendingTransfers: [WatchLocationPendingTransfer] = []
    var lastTransferDate: Date?
    var lastAckedSequence: Int?
    /// Low-power fixes taken while the iPhone records (#173); never sent unless promoted.
    var standby = WatchStandbyBuffer()
    private var visitRecordingVersion = 1
    /// A place the wearer reached but has not yet stayed at long enough to count as a visit.
    private var visitCandidate: WatchLocationSyncVisit?

    /// Keep the open visit after acknowledging arrival so departure can follow.
    /// A place becomes a visit only once the wearer stayed within
    /// `WatchStayRules.radius` for `WatchStayRules.minimumStay`; until then it is
    /// only a candidate, so steady movement never leaves 0-minute stops (#620).
    /// Returns true when the visit list changed (a stay was confirmed or ended).
    @discardableResult
    mutating func recordPoint(_ point: WatchLocationSyncPoint) -> Bool {
        points.append(point)
        let location = CLLocation(latitude: point.latitude, longitude: point.longitude)
        if let index = visits.lastIndex(where: { $0.departedAt == nil }) {
            let visit = visits[index]
            guard point.timestamp >= visit.arrivedAt else { return false }
            let origin = CLLocation(latitude: visit.latitude, longitude: visit.longitude)
            guard location.distance(from: origin) >= WatchStayRules.radius else { return false }
            visits[index].departedAt = point.timestamp
            visitCandidate = candidate(at: point)
            return true
        }
        guard let current = visitCandidate else {
            visitCandidate = candidate(at: point)
            return false
        }
        guard point.timestamp >= current.arrivedAt else { return false }
        let origin = CLLocation(latitude: current.latitude, longitude: current.longitude)
        guard location.distance(from: origin) < WatchStayRules.settleRadius else {
            // Still moving: the earlier spot was only a waypoint.
            visitCandidate = candidate(at: point)
            return false
        }
        guard point.timestamp.timeIntervalSince(current.arrivedAt) >= WatchStayRules.minimumStay else { return false }
        visits.append(current)
        visitCandidate = nil
        return true
    }

    private func candidate(at point: WatchLocationSyncPoint) -> WatchLocationSyncVisit {
        WatchLocationSyncVisit(
            id: UUID(), latitude: point.latitude, longitude: point.longitude,
            arrivedAt: point.timestamp, departedAt: nil,
            horizontalAccuracy: point.horizontalAccuracy
        )
    }

    /// The Watch takes over recording: keep the standby fixes the iPhone did not cover.
    @discardableResult
    mutating func promoteStandby(phoneCoveredUntil: Date?,
                                 policy: RecordingHandoffPolicy = RecordingHandoffPolicy()) -> Int {
        let promoted = policy.promotableStandbyPoints(standby.points, phoneCoveredUntil: phoneCoveredUntil)
        standby.removeAll()
        promoted.forEach { recordPoint($0) }
        return promoted.count
    }

    /// Recording ended: close the open visit. A candidate that did not last the
    /// minimum stay is dropped, so starting or stopping while moving saves no stop.
    mutating func endVisit(at date: Date) {
        if let current = visitCandidate {
            visitCandidate = nil
            if date.timeIntervalSince(current.arrivedAt) >= WatchStayRules.minimumStay {
                var stay = current
                stay.departedAt = date
                visits.append(stay)
            }
        }
        guard let index = visits.lastIndex(where: { $0.departedAt == nil }) else { return }
        visits[index].departedAt = max(visits[index].arrivedAt, date)
    }

    mutating func acknowledge(_ transfer: WatchLocationPendingTransfer) {
        points.removeAll { transfer.pointIDs.contains($0.id) }
        // An arrival acknowledgement must not discard a later departure.
        visits.removeAll { visit in
            visit.departedAt != nil && (transfer.visits ?? []).contains(visit)
        }
        let remainingSessionIDs = Set(points.map(\.sessionID))
        sessions.removeAll {
            transfer.sessionIDs.contains($0.id) && $0.endedAt != nil &&
            !remainingSessionIDs.contains($0.id) &&
            (transfer.endedSessionIDs ?? []).contains($0.id)
        }
        pendingTransfers.removeAll { $0.sequence == transfer.sequence }
        lastAckedSequence = max(lastAckedSequence ?? transfer.sequence, transfer.sequence)
    }

    /// Shared by WatchConnectivity and the simulator replay so batching and
    /// acknowledgement behavior are exercised without a physical watch.
    func makePayload(maxPoints: Int = 500, generatedAt: Date = Date()) -> WatchLocationSyncPayload? {
        precondition(maxPoints > 0)
        let points = Array(points.prefix(maxPoints))
        let pointSessionIDs = Set(points.map(\.sessionID))
        let sessions = sessions.filter { session in
            pointSessionIDs.contains(session.id) || session.id == activeSessionID ||
            session.endedAt != nil || points.isEmpty
        }
        guard !sessions.isEmpty || !points.isEmpty || !visits.isEmpty else { return nil }
        return WatchLocationSyncPayload(
            deviceID: deviceID, sequence: nextSequence, generatedAt: generatedAt,
            isTrackingEnabled: activeSessionID != nil, activeSessionID: activeSessionID,
            sessions: sessions, points: points, visits: visits
        )
    }

    mutating func registerTransfer(_ payload: WatchLocationSyncPayload) {
        pendingTransfers.append(WatchLocationPendingTransfer(
            sequence: payload.sequence, sessionIDs: Set(payload.sessions.map(\.id)),
            pointIDs: Set(payload.points.map(\.id)), visitIDs: Set(payload.visits.map(\.id)),
            createdAt: payload.generatedAt, visits: payload.visits,
            endedSessionIDs: Set(payload.sessions.filter { $0.endedAt != nil }.map(\.id))
        ))
        nextSequence += 1
        lastTransferDate = payload.generatedAt
    }

    func needsFollowup(after transfer: WatchLocationPendingTransfer) -> Bool {
        let hasUnsentVisit = visits.contains { !(transfer.visits ?? []).contains($0) }
        return !points.isEmpty || sessions.contains(where: { $0.endedAt != nil }) ||
            visits.contains(where: { $0.departedAt != nil }) || hasUnsentVisit
    }

    init(deviceID: UUID) {
        self.deviceID = deviceID
    }

    private enum CodingKeys: String, CodingKey {
        case deviceID
        case nextSequence
        case sessions
        case points
        case visits
        case activeSessionID
        case pendingTransfers
        case lastTransferDate
        case lastAckedSequence
        case standby
        case visitRecordingVersion
        case visitCandidate
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        deviceID = try container.decode(UUID.self, forKey: .deviceID)
        nextSequence = try container.decodeIfPresent(Int.self, forKey: .nextSequence) ?? 1
        sessions = try container.decodeIfPresent([WatchLocationSyncSession].self, forKey: .sessions) ?? []
        points = try container.decodeIfPresent([WatchLocationSyncPoint].self, forKey: .points) ?? []
        visits = try container.decodeIfPresent([WatchLocationSyncVisit].self, forKey: .visits) ?? []
        activeSessionID = try container.decodeIfPresent(UUID.self, forKey: .activeSessionID)
        pendingTransfers = try container.decodeIfPresent([WatchLocationPendingTransfer].self, forKey: .pendingTransfers) ?? []
        lastTransferDate = try container.decodeIfPresent(Date.self, forKey: .lastTransferDate)
        lastAckedSequence = try container.decodeIfPresent(Int.self, forKey: .lastAckedSequence)
        standby = try container.decodeIfPresent(WatchStandbyBuffer.self, forKey: .standby) ?? WatchStandbyBuffer()
        visitCandidate = try container.decodeIfPresent(WatchLocationSyncVisit.self, forKey: .visitCandidate)
        let previousVersion = try container.decodeIfPresent(Int.self, forKey: .visitRecordingVersion) ?? 0
        if previousVersion == 0, visits.isEmpty, !points.isEmpty {
            // Older releases retained route points but never created visits.
            // Recover only still-queued points; already delivered history is
            // no longer available on the Watch.
            let recordedPoints = points.sorted { $0.timestamp < $1.timestamp }
            points = []
            for point in recordedPoints {
                recordPoint(point)
            }
            if activeSessionID == nil, let lastPoint = recordedPoints.last {
                endVisit(at: lastPoint.timestamp)
            }
        }
    }
}

struct WatchLocationPendingTransfer: Codable {
    var sequence: Int
    var sessionIDs: Set<UUID>
    var pointIDs: Set<UUID>
    var visitIDs: Set<UUID>
    var createdAt: Date
    // Missing in queues persisted by versions before visit syncing.
    var visits: [WatchLocationSyncVisit]?
    var endedSessionIDs: Set<UUID>?
}

extension WatchLocationPendingTransfer {
    private enum CodingKeys: String, CodingKey {
        case sequence, sessionIDs, pointIDs, visitIDs, createdAt, visits, endedSessionIDs
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        sequence = try container.decode(Int.self, forKey: .sequence)
        sessionIDs = try container.decodeIfPresent(Set<UUID>.self, forKey: .sessionIDs) ?? []
        pointIDs = try container.decodeIfPresent(Set<UUID>.self, forKey: .pointIDs) ?? []
        visitIDs = try container.decodeIfPresent(Set<UUID>.self, forKey: .visitIDs) ?? []
        createdAt = try container.decode(Date.self, forKey: .createdAt)
        visits = try container.decodeIfPresent([WatchLocationSyncVisit].self, forKey: .visits)
        endedSessionIDs = try container.decodeIfPresent(Set<UUID>.self, forKey: .endedSessionIDs)
    }
}
