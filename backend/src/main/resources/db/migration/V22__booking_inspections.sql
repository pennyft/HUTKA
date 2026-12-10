ALTER TABLE bookings
    ADD COLUMN pickup_odometer_km INTEGER CHECK (pickup_odometer_km >= 0),
    ADD COLUMN pickup_fuel_or_charge_percent INTEGER CHECK (pickup_fuel_or_charge_percent BETWEEN 0 AND 100),
    ADD COLUMN pickup_existing_damage VARCHAR(1000),
    ADD COLUMN return_odometer_km INTEGER CHECK (return_odometer_km >= 0),
    ADD COLUMN return_fuel_or_charge_percent INTEGER CHECK (return_fuel_or_charge_percent BETWEEN 0 AND 100),
    ADD CONSTRAINT booking_pickup_readings_complete
        CHECK ((pickup_odometer_km IS NULL) = (pickup_fuel_or_charge_percent IS NULL)),
    ADD CONSTRAINT booking_return_readings_complete
        CHECK ((return_odometer_km IS NULL) = (return_fuel_or_charge_percent IS NULL));
