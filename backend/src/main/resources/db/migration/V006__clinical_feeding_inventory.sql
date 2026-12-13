CREATE TABLE inventory_items (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,code VARCHAR(32) NOT NULL UNIQUE,name VARCHAR(160) NOT NULL,
 kind VARCHAR(16) NOT NULL,unit VARCHAR(24) NOT NULL,strength VARCHAR(80),minimum_quantity DECIMAL(18,3) NOT NULL DEFAULT 0,
 active BOOLEAN NOT NULL DEFAULT TRUE,version BIGINT NOT NULL DEFAULT 0,created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,
 CHECK(kind IN ('FOOD','MEDICINE','SUPPLY')),CHECK(minimum_quantity>=0),INDEX ix_inventory_name(kind,active,name,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE inventory_batches (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,item_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 batch_number VARCHAR(80) NOT NULL,expiry_date DATE,supplier_name VARCHAR(160) NOT NULL,supplier_reference VARCHAR(120),
 available_quantity DECIMAL(18,3) NOT NULL DEFAULT 0,received_at DATETIME(6) NOT NULL,
 UNIQUE(item_id,batch_number),FOREIGN KEY(item_id) REFERENCES inventory_items(id),CHECK(available_quantity>=0),INDEX ix_inventory_fefo(item_id,expiry_date,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE inventory_stock_transactions (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,batch_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 transaction_type VARCHAR(24) NOT NULL,quantity_delta DECIMAL(18,3) NOT NULL,reason VARCHAR(500) NOT NULL,
 performed_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,operation_key VARCHAR(180) NOT NULL UNIQUE,request_hash BINARY(32) NOT NULL,
 created_at DATETIME(6) NOT NULL,FOREIGN KEY(batch_id) REFERENCES inventory_batches(id),FOREIGN KEY(performed_by) REFERENCES users(id),
 CHECK(quantity_delta<>0),CHECK(transaction_type IN ('RECEIPT','ADJUST_IN','ADJUST_OUT','DISPENSE','FEEDING','EXPIRED_DISPOSAL')),
 CHECK((transaction_type IN ('RECEIPT','ADJUST_IN') AND quantity_delta>0) OR (transaction_type IN ('ADJUST_OUT','DISPENSE','FEEDING','EXPIRED_DISPOSAL') AND quantity_delta<0)),INDEX ix_stock_history(batch_id,created_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE animal_health_records (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 record_type VARCHAR(24) NOT NULL,observed_at DATETIME(6) NOT NULL,recorded_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 weight_kg DECIMAL(10,3),temperature_c DECIMAL(5,2),observation TEXT NOT NULL,symptoms TEXT,diagnosis TEXT,
 health_status VARCHAR(24) NOT NULL,follow_up_at DATETIME(6),vaccine_name VARCHAR(160),
 version BIGINT NOT NULL DEFAULT 0,created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,
 FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(recorded_by) REFERENCES users(id),
 CHECK(weight_kg IS NULL OR weight_kg>0),CHECK(record_type IN ('OBSERVATION','EXAM','VACCINATION','WEIGHT','DIAGNOSIS')),
 CHECK(health_status IN ('HEALTHY','UNDER_OBSERVATION','ILL','QUARANTINED','RECOVERING')),
 INDEX ix_health_history(animal_id,observed_at,id),INDEX ix_health_followup(follow_up_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE health_record_attachments (
 health_record_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,file_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 PRIMARY KEY(health_record_id,file_id),FOREIGN KEY(health_record_id) REFERENCES animal_health_records(id),FOREIGN KEY(file_id) REFERENCES uploaded_files(id)
) ENGINE=InnoDB;
CREATE TABLE veterinary_visits (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 veterinarian_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,scheduled_at DATETIME(6) NOT NULL,completed_at DATETIME(6),
 status VARCHAR(24) NOT NULL DEFAULT 'SCHEDULED',notes TEXT,health_record_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(veterinarian_id) REFERENCES staff_profiles(id),FOREIGN KEY(health_record_id) REFERENCES animal_health_records(id),
 CHECK(status IN ('SCHEDULED','COMPLETED','CANCELLED')),INDEX ix_vet_visits(veterinarian_id,scheduled_at),INDEX ix_animal_visits(animal_id,scheduled_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE animal_treatments (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 health_record_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,veterinarian_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 diagnosis TEXT NOT NULL,treatment_plan TEXT NOT NULL,starts_on DATE NOT NULL,ends_on DATE,status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
 created_at DATETIME(6) NOT NULL,version BIGINT NOT NULL DEFAULT 0,FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(health_record_id) REFERENCES animal_health_records(id),FOREIGN KEY(veterinarian_id) REFERENCES staff_profiles(id),
 CHECK(ends_on IS NULL OR ends_on>=starts_on),CHECK(status IN ('ACTIVE','COMPLETED','CANCELLED')),INDEX ix_animal_treatments(animal_id,status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE treatment_prescriptions (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,treatment_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 medication_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,dose_quantity DECIMAL(18,3) NOT NULL,route VARCHAR(40) NOT NULL,
 frequency_notes VARCHAR(255) NOT NULL,instructions TEXT,FOREIGN KEY(treatment_id) REFERENCES animal_treatments(id),FOREIGN KEY(medication_id) REFERENCES inventory_items(id),CHECK(dose_quantity>0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE treatment_schedules (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,prescription_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 due_at DATETIME(6) NOT NULL,assigned_staff_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
 FOREIGN KEY(prescription_id) REFERENCES treatment_prescriptions(id),FOREIGN KEY(assigned_staff_id) REFERENCES staff_profiles(id),UNIQUE(prescription_id,due_at),
 CHECK(status IN ('PENDING','ADMINISTERED','MISSED','CANCELLED')),INDEX ix_treatment_tasks(assigned_staff_id,status,due_at)
) ENGINE=InnoDB;
CREATE TABLE treatment_administrations (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,schedule_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 administered_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,administered_at DATETIME(6) NOT NULL,quantity DECIMAL(18,3) NOT NULL,notes TEXT,
 FOREIGN KEY(schedule_id) REFERENCES treatment_schedules(id),FOREIGN KEY(administered_by) REFERENCES users(id),CHECK(quantity>0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE treatment_administration_stock (
 administration_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,stock_transaction_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,quantity DECIMAL(18,3) NOT NULL,
 PRIMARY KEY(administration_id,stock_transaction_id),FOREIGN KEY(administration_id) REFERENCES treatment_administrations(id),FOREIGN KEY(stock_transaction_id) REFERENCES inventory_stock_transactions(id),CHECK(quantity>0)
) ENGINE=InnoDB;
CREATE TABLE feeding_schedules (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 assigned_staff_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,food_item_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 quantity DECIMAL(18,3) NOT NULL,local_time TIME NOT NULL,recurrence VARCHAR(16) NOT NULL,starts_on DATE NOT NULL,ends_on DATE,timezone VARCHAR(64) NOT NULL,
 active BOOLEAN NOT NULL DEFAULT TRUE,created_at DATETIME(6) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(assigned_staff_id) REFERENCES staff_profiles(id),FOREIGN KEY(food_item_id) REFERENCES inventory_items(id),
 CHECK(quantity>0),CHECK(ends_on IS NULL OR ends_on>=starts_on),CHECK(recurrence IN ('DAILY','WEEKLY')),INDEX ix_feeding_active(active,starts_on,ends_on)
) ENGINE=InnoDB;
CREATE TABLE feeding_schedule_weekdays (
 schedule_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,weekday TINYINT NOT NULL,
 PRIMARY KEY(schedule_id,weekday),FOREIGN KEY(schedule_id) REFERENCES feeding_schedules(id),CHECK(weekday BETWEEN 1 AND 7)
) ENGINE=InnoDB;
CREATE TABLE feeding_occurrences (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,schedule_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 animal_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,assigned_staff_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 food_item_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,due_at DATETIME(6) NOT NULL,expected_quantity DECIMAL(18,3) NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'PENDING',missed_at DATETIME(6),UNIQUE(schedule_id,due_at),
 FOREIGN KEY(schedule_id) REFERENCES feeding_schedules(id),FOREIGN KEY(animal_id) REFERENCES animals(id),FOREIGN KEY(assigned_staff_id) REFERENCES staff_profiles(id),FOREIGN KEY(food_item_id) REFERENCES inventory_items(id),
 CHECK(status IN ('PENDING','COMPLETED','MISSED','CANCELLED')),INDEX ix_feeding_tasks(assigned_staff_id,status,due_at),INDEX ix_animal_feeding(animal_id,due_at)
) ENGINE=InnoDB;
CREATE TABLE feeding_logs (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,occurrence_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 completed_by CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,completed_at DATETIME(6) NOT NULL,actual_quantity DECIMAL(18,3) NOT NULL,observation TEXT,
 FOREIGN KEY(occurrence_id) REFERENCES feeding_occurrences(id),FOREIGN KEY(completed_by) REFERENCES users(id),CHECK(actual_quantity>=0),INDEX ix_feeding_completion(completed_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE operational_alerts (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,source_key VARCHAR(180) NOT NULL UNIQUE,kind VARCHAR(32) NOT NULL,
 resource_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,recipient_user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
 message VARCHAR(500) NOT NULL,active BOOLEAN NOT NULL DEFAULT TRUE,created_at DATETIME(6) NOT NULL,
 FOREIGN KEY(recipient_user_id) REFERENCES users(id),INDEX ix_operational_alerts(active,kind,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
