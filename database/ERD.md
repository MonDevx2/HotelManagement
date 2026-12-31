# Entity-Relationship Diagram (ERD) — BFhotel Management System (20 Tables)

```mermaid
erDiagram
    ROLES ||--o{ USERS : "assigns"
    USERS ||--o{ GUESTS : "optional account"
    USERS ||--o{ RESERVATIONS : "created_by"
    USERS ||--o{ PAYMENTS : "received_by"
    USERS ||--o{ MAINTENANCE_TICKETS : "reported_by"
    USERS ||--o{ HOUSEKEEPING_LOGS : "staff_id"
    USERS ||--o{ STOCK_MOVEMENTS : "created_by"
    USERS ||--o{ AUDIT_LOGS : "actor_user_id"

    ROOM_TYPES ||--o{ ROOMS : "categorizes"
    ROOM_TYPES ||--o{ RESERVATIONS : "requested_type"
    ROOM_TYPES ||--o{ SEASONAL_RATES : "dynamic_pricing"

    ROOMS ||--o{ RESERVATIONS : "assigned_room"
    ROOMS ||--o{ MAINTENANCE_TICKETS : "has_issues"
    ROOMS ||--o{ HOUSEKEEPING_LOGS : "status_history"

    GUESTS ||--o{ RESERVATIONS : "books"
    RESERVATIONS ||--o{ STAY_GUESTS : "sleeps_in"
    RESERVATIONS ||--o{ RESERVATION_CHARGES : "folio_items"
    RESERVATIONS ||--o{ PAYMENTS : "settled_by"
    RESERVATIONS ||--o{ REFUNDS : "money_returned"
    USERS ||--o{ REFUNDS : "requested_by, decided_by"
    RESERVATIONS ||--o{ STOCK_MOVEMENTS : "minibar_deductions"
    RESERVATIONS ||--o{ NOTIFICATION_LOGS : "alerts"

    INVENTORY_ITEMS ||--o{ STOCK_MOVEMENTS : "tracks"
    INVENTORY_ITEMS ||--o{ STOCK_ADJUSTMENT_REQUESTS : "correction_requests"
    USERS ||--o{ STOCK_ADJUSTMENT_REQUESTS : "requested_by, decided_by"

    ROLES {
        bigint id PK
        varchar code UK
        varchar name
    }

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        varchar full_name
        bigint role_id FK
        boolean is_active
        timestamp last_login_at
    }

    ROOM_TYPES {
        bigint id PK
        varchar code UK
        varchar name
        varchar name_en
        decimal base_price
        int max_adults
        int max_children
        int size_sqm
        varchar bed_type
    }

    ROOMS {
        bigint id PK
        varchar room_number UK
        int floor
        bigint room_type_id FK
        varchar status "AVAILABLE|OCCUPIED|RESERVED|OUT_OF_ORDER"
        varchar housekeeping_status "CLEAN|DIRTY|CLEANING|INSPECTING"
    }

    GUESTS {
        bigint id PK
        varchar first_name
        varchar last_name
        varchar email
        varchar phone
        varchar id_number
        varchar vip_level
    }

    RESERVATIONS {
        bigint id PK
        varchar confirmation_code UK
        bigint guest_id FK
        bigint room_type_id FK
        bigint room_id FK
        date check_in_date
        date check_out_date
        varchar status
        decimal nightly_rate
        int nights
        decimal room_subtotal
        decimal extra_charges
        decimal discount_amount
        varchar promo_code
        decimal tax_amount
        decimal total_amount
        decimal paid_amount
        decimal refunded_amount
        decimal deposit_amount
        timestamp deposit_due_at
        date free_cancel_until
        int late_cancel_fee_percent
        int no_show_fee_percent
        timestamp closed_at
        varchar close_reason
        varchar partner_reference UK
        timestamp online_check_in_at
        varchar arrival_time
    }

    STAY_GUESTS {
        bigint id PK
        bigint reservation_id FK
        varchar first_name
        varchar middle_name
        varchar last_name
        varchar gender "M|F"
        varchar nationality "ISO 3166 alpha-3"
        varchar id_number
        date birth_date
        varchar phone
        timestamp reported_at
    }

    RESERVATION_CHARGES {
        bigint id PK
        bigint reservation_id FK
        varchar category
        varchar description
        int quantity
        decimal unit_price
        decimal amount
    }

    PAYMENTS {
        bigint id PK
        bigint reservation_id FK
        varchar payment_reference UK
        decimal amount
        varchar method "CASH|CREDIT_CARD|PROMPTPAY|BANK_TRANSFER"
        varchar status "PENDING|COMPLETED|REFUNDED|FAILED"
        text slip_data
        timestamp verified_at
    }

    REFUNDS {
        bigint id PK
        bigint reservation_id FK
        varchar refund_reference UK
        decimal amount
        varchar status "PENDING|COMPLETED|REJECTED"
        varchar reason
        varchar payout_details
        varchar method
        varchar payout_reference
        varchar decision_note
        bigint requested_by FK
        bigint decided_by FK
        timestamp requested_at
        timestamp decided_at
    }

    BOOKING_POLICY {
        int id PK "always 1"
        int deposit_percent
        int hold_hours
        int free_cancel_days
        int late_cancel_fee_percent
        int no_show_fee_percent
        decimal front_desk_slip_limit
    }

    STOCK_ADJUSTMENT_REQUESTS {
        bigint id PK
        bigint item_id FK
        int delta_qty
        varchar reason
        varchar status "PENDING|APPROVED|REJECTED"
        bigint requested_by FK
        bigint decided_by FK
        timestamp requested_at
        timestamp decided_at
    }

    PROMOTIONS {
        bigint id PK
        varchar code UK
        varchar name
        varchar discount_type "PERCENT|FIXED"
        decimal discount_value
        int min_nights
        date valid_from
        date valid_to
        int max_uses
        int used_count
        boolean is_active
    }

    SEASONAL_RATES {
        bigint id PK
        varchar name
        bigint room_type_id FK
        date start_date
        date end_date
        decimal price_multiplier
        boolean is_active
    }

    INVENTORY_ITEMS {
        bigint id PK
        varchar sku UK
        varchar name
        varchar category "MINIBAR|HOUSEKEEPING|AMENITY"
        decimal unit_price
        int stock_qty
        int reorder_level
        boolean is_active
    }

    STOCK_MOVEMENTS {
        bigint id PK
        bigint item_id FK
        int delta_qty
        varchar reason
        bigint reservation_id FK
        bigint created_by FK
    }

    NOTIFICATION_LOGS {
        bigint id PK
        varchar channel "EMAIL|LINE|SMS"
        varchar recipient
        varchar subject
        text message
        varchar status "SIMULATED|SENT|FAILED"
        bigint reservation_id FK
    }

    MAINTENANCE_TICKETS {
        bigint id PK
        bigint room_id FK
        varchar title
        varchar priority
        varchar status
    }

    HOUSEKEEPING_LOGS {
        bigint id PK
        bigint room_id FK
        bigint staff_id FK
        varchar previous_status
        varchar new_status
    }

    AUDIT_LOGS {
        bigint id PK
        bigint actor_user_id FK
        varchar action
        varchar entity_type
        varchar entity_id
        text details
    }
```
