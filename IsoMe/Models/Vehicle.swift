import Foundation
import SwiftData

@Model
final class Vehicle {
    var id: UUID
    var name: String
    var make: String?
    var model: String?
    var year: Int?
    /// At most the last four characters of the plate; the full plate is never stored.
    var licensePlateLast4: String?
    var isDefault: Bool
    var isArchived: Bool
    var notes: String?
    var createdAt: Date
    var updatedAt: Date

    init(
        id: UUID = UUID(),
        name: String,
        make: String? = nil,
        model: String? = nil,
        year: Int? = nil,
        licensePlateLast4: String? = nil,
        isDefault: Bool = false,
        isArchived: Bool = false,
        notes: String? = nil,
        now: Date = Date()
    ) {
        self.id = id
        self.name = name
        self.make = make
        self.model = model
        self.year = year
        self.licensePlateLast4 = licensePlateLast4.map { Vehicle.last4($0) }
        self.isDefault = isDefault
        self.isArchived = isArchived
        self.notes = notes
        self.createdAt = now
        self.updatedAt = now
    }

    static func last4(_ plate: String) -> String {
        String(plate.trimmingCharacters(in: .whitespacesAndNewlines).suffix(4))
    }

    /// Makes `vehicle` the only default among `vehicles`. An archived vehicle can't be the default.
    static func setDefault(_ vehicle: Vehicle, among vehicles: [Vehicle], now: Date = Date()) {
        guard !vehicle.isArchived else { return }
        for other in vehicles where other.isDefault && other.id != vehicle.id {
            other.isDefault = false
            other.updatedAt = now
        }
        vehicle.isDefault = true
        vehicle.updatedAt = now
    }

    /// Archives a vehicle (trips keep their `vehicleNameSnapshot`) and hands the default to
    /// the oldest remaining active vehicle, so there is exactly one default whenever one exists.
    static func archive(_ vehicle: Vehicle, among vehicles: [Vehicle], now: Date = Date()) {
        vehicle.isArchived = true
        vehicle.isDefault = false
        vehicle.updatedAt = now
        let active = vehicles.filter { !$0.isArchived && $0.id != vehicle.id }
        if !active.contains(where: { $0.isDefault }),
           let next = active.min(by: { $0.createdAt < $1.createdAt }) {
            setDefault(next, among: vehicles, now: now)
        }
    }
}
