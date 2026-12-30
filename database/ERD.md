# Entity-Relationship Diagram (ERD) — Grand Aurora Hotel Management System

```mermaid
erDiagram
    ROLES ||--o{ USERS : "assigns"
    USERS ||--o{ GUESTS : "optional account"
    USERS ||--o{ RESERVATIONS : "created_by"
    USERS ||--o{ PAYMENTS : "received_by"
    USERS ||--o{ MAINTENANCE_TICKETS : "reported_by"
    USERS ||--o{ HOUSEKEEPING_LOGS : "staff_id"
    USERS ||--o{ AUDIT_LOGS : "actor_user_id"

    ROOM_TYPES ||--o{ ROOMS : "categorizes"
    ROOM_TYPES ||--o{ RESERVATIONS : "requested_type"

    ROOMS ||--o{ RESERVATIONS : "assigned_room"
    ROOMS ||--o{ MAINTENANCE_TICKETS : "has_issues"
    ROOMS ||--o{ HOUSEKEEPING_LOGS : "status_history"

    GUESTS ||--o{ RESERVATIONS : "books"
    RESERVATIONS ||--o{ RESERVATION_CHARGES : "folio_items"
    RESERVATIONS ||--o{ PAYMENTS : "settled_by"

    ROLES {
        bigint id PK
        varchar code UK
        varchar name
        varchar description
    }

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar phone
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
        text amenities_json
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
        bigint user_id FK
        varchar first_name
        varchar last_name
        varchar email
        varchar phone
        varchar id_type
        varchar id_number
        varchar nationality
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
        varchar status "PENDING|CONFIRMED|CHECKED_IN|CHECKED_OUT|CANCELLED|NO_SHOW"
        varchar source "WEBSITE|WALK_IN|PHONE|OTA"
        decimal nightly_rate
        int nights
        decimal room_subtotal
        decimal extra_charges
        decimal tax_amount
        decimal discount_amount
        decimal total_amount
        decimal paid_amount
    }

    RESERVATION_CHARGES {
        bigint id PK
        bigint reservation_id FK
        varchar category
        varchar description
        int quantity
        decimal unit_price
        decimal amount
        timestamp charged_at
    }

    PAYMENTS {
        bigint id PK
        bigint reservation_id FK
        varchar payment_reference UK
        decimal amount
        varchar method "CASH|CREDIT_CARD|PROMPTPAY|BANK_TRANSFER"
        varchar status "PENDING|COMPLETED|REFUNDED|FAILED"
        timestamp paid_at
    }

    MAINTENANCE_TICKETS {
        bigint id PK
        bigint room_id FK
        varchar title
        varchar priority "LOW|MEDIUM|HIGH|URGENT"
        varchar status "OPEN|IN_PROGRESS|RESOLVED|CANCELLED"
        varchar assigned_to
    }

    HOUSEKEEPING_LOGS {
        bigint id PK
        bigint room_id FK
        bigint staff_id FK
        varchar previous_status
        varchar new_status
        varchar note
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
