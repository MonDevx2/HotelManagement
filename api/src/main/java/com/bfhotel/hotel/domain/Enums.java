package com.bfhotel.hotel.domain;

public class Enums {
    public enum RoomStatus {
        AVAILABLE, OCCUPIED, RESERVED, OUT_OF_ORDER
    }

    public enum HousekeepingStatus {
        CLEAN, DIRTY, CLEANING, INSPECTING
    }

    public enum ReservationStatus {
        PENDING, CONFIRMED, CHECKED_IN, CHECKED_OUT, CANCELLED, NO_SHOW
    }

    public enum ReservationSource {
        WEBSITE, WALK_IN, PHONE, OTA
    }

    public enum PaymentMethod {
        CASH, CREDIT_CARD, PROMPTPAY, BANK_TRANSFER
    }

    public enum PaymentStatus {
        PENDING, COMPLETED, REFUNDED, FAILED
    }

    public enum RefundStatus {
        PENDING, COMPLETED, REJECTED
    }

    public enum StockRequestStatus {
        PENDING, APPROVED, REJECTED
    }

    public enum ChargeCategory {
        ROOM_SERVICE, MINIBAR, LAUNDRY, BREAKFAST, SPA, LATE_CHECKOUT, OTHER
    }

    public enum MaintenancePriority {
        LOW, MEDIUM, HIGH, URGENT
    }

    public enum MaintenanceStatus {
        OPEN, IN_PROGRESS, RESOLVED, CANCELLED
    }

    public enum IdType {
        NATIONAL_ID, PASSPORT, DRIVER_LICENSE
    }

    public enum VipLevel {
        STANDARD, SILVER, GOLD, PLATINUM
    }

    public enum DiscountType {
        PERCENT, FIXED
    }

    public enum InventoryCategory {
        MINIBAR, HOUSEKEEPING, AMENITY
    }

    public enum NotificationChannel {
        EMAIL, LINE, SMS
    }
}
