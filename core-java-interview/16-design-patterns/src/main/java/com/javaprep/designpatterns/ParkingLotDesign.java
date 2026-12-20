package com.javaprep.designpatterns;

import com.javaprep.common.Check;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Low-level design interview classic: a multi-floor parking lot.
 * Requirements: spot sizes (SMALL/MEDIUM/LARGE), vehicles fit in their size or bigger, ticket on entry,
 * pricing strategy on exit, nearest-floor-first allocation, thread-safe entry gates, availability board.
 * Patterns used: Strategy (pricing, allocation), Factory (vehicles via enum), Observer (display board),
 * immutable records for tickets/receipts, injected Clock for testability.
 */
public final class ParkingLotDesign {

    enum SpotSize { SMALL, MEDIUM, LARGE }

    enum VehicleType {
        BIKE(SpotSize.SMALL), CAR(SpotSize.MEDIUM), TRUCK(SpotSize.LARGE);
        final SpotSize needs;
        VehicleType(SpotSize needs) { this.needs = needs; }
    }

    record Vehicle(String plate, VehicleType type) { }
    record Spot(int floor, int number, SpotSize size) { }
    record Ticket(long id, Vehicle vehicle, Spot spot, Instant entry) { }
    record Receipt(Ticket ticket, Instant exit, long amountRupees) { }

    /** Strategy: pricing. */
    interface PricingStrategy { long price(VehicleType type, Duration parked); }

    static final class HourlyPricing implements PricingStrategy {
        private final Map<VehicleType, Long> perHour = new EnumMap<>(Map.of(VehicleType.BIKE, 10L, VehicleType.CAR, 40L, VehicleType.TRUCK, 100L));
        public long price(VehicleType type, Duration parked) {
            long hours = Math.max(1, (parked.toMinutes() + 59) / 60);           // round up, minimum one hour
            return hours * perHour.get(type);
        }
    }

    /** Observer: availability board. */
    interface AvailabilityListener { void changed(SpotSize size, int free); }

    static final class ParkingLot {
        private final List<Map<SpotSize, ConcurrentLinkedDeque<Spot>>> freeByFloor = new ArrayList<>();   // lock-free per size
        private final Map<Long, Ticket> active = new ConcurrentHashMap<>();
        private final Map<String, Long> plateToTicket = new ConcurrentHashMap<>();
        private final Map<SpotSize, AtomicInteger> freeCount = new EnumMap<>(SpotSize.class);
        private final List<AvailabilityListener> listeners = new ArrayList<>();
        private final AtomicLong ticketIds = new AtomicLong();
        private final PricingStrategy pricing;
        private final Clock clock;

        ParkingLot(int floors, Map<SpotSize, Integer> spotsPerFloor, PricingStrategy pricing, Clock clock) {
            this.pricing = pricing;
            this.clock = clock;
            for (SpotSize s : SpotSize.values()) freeCount.put(s, new AtomicInteger());
            for (int f = 0; f < floors; f++) {
                Map<SpotSize, ConcurrentLinkedDeque<Spot>> floor = new EnumMap<>(SpotSize.class);
                int n = 1;
                for (SpotSize s : SpotSize.values()) {
                    ConcurrentLinkedDeque<Spot> q = new ConcurrentLinkedDeque<>();
                    for (int i = 0; i < spotsPerFloor.getOrDefault(s, 0); i++) { q.add(new Spot(f, n++, s)); freeCount.get(s).incrementAndGet(); }
                    floor.put(s, q);
                }
                freeByFloor.add(floor);
            }
        }

        void addListener(AvailabilityListener l) { listeners.add(l); }

        /** Nearest floor first; smallest fitting size first. Returns empty when full. */
        Optional<Ticket> park(Vehicle v) {
            if (plateToTicket.containsKey(v.plate())) throw new IllegalStateException(v.plate() + " is already parked");
            for (Map<SpotSize, ConcurrentLinkedDeque<Spot>> floor : freeByFloor) {
                for (SpotSize size : SpotSize.values()) {
                    if (size.compareTo(v.type().needs) < 0) continue;        // too small
                    Spot spot = floor.get(size).pollFirst();                 // atomic claim: no double booking
                    if (spot != null) {
                        Ticket t = new Ticket(ticketIds.incrementAndGet(), v, spot, clock.instant());
                        active.put(t.id(), t);
                        plateToTicket.put(v.plate(), t.id());
                        notify(size, freeCount.get(size).decrementAndGet());
                        return Optional.of(t);
                    }
                }
            }
            return Optional.empty();
        }

        Receipt exit(long ticketId) {
            Ticket t = active.remove(ticketId);
            if (t == null) throw new IllegalArgumentException("invalid or already used ticket " + ticketId);
            plateToTicket.remove(t.vehicle().plate());
            Instant now = clock.instant();
            freeByFloor.get(t.spot().floor()).get(t.spot().size()).addFirst(t.spot());
            notify(t.spot().size(), freeCount.get(t.spot().size()).incrementAndGet());
            return new Receipt(t, now, pricing.price(t.vehicle().type(), Duration.between(t.entry(), now)));
        }

        int free(SpotSize s) { return freeCount.get(s).get(); }

        private void notify(SpotSize s, int free) { listeners.forEach(l -> l.changed(s, free)); }
    }

    /** A clock the test can move forward. */
    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-20T09:00:00Z");
        public ZoneOffset getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId z) { return this; }
        public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    public static void main(String[] args) throws Exception {
        Check.section("Parking lot LLD");
        MutableClock clock = new MutableClock();
        ParkingLot lot = new ParkingLot(2, Map.of(SpotSize.SMALL, 1, SpotSize.MEDIUM, 2, SpotSize.LARGE, 1), new HourlyPricing(), clock);
        List<String> board = new ArrayList<>();
        lot.addListener((size, free) -> board.add(size + "=" + free));

        Ticket car = lot.park(new Vehicle("KA-01", VehicleType.CAR)).orElseThrow();
        Check.eq("car gets a MEDIUM spot on floor 0", car.spot().floor() + "/" + car.spot().size(), "0/MEDIUM");
        Ticket bike1 = lot.park(new Vehicle("KA-B1", VehicleType.BIKE)).orElseThrow();
        Ticket bike2 = lot.park(new Vehicle("KA-B2", VehicleType.BIKE)).orElseThrow();
        Check.eq("2nd bike: small spot on floor 0 taken → upsized to MEDIUM on floor 0", bike2.spot().floor() + "/" + bike2.spot().size(), "0/MEDIUM");
        Ticket truck = lot.park(new Vehicle("KA-T1", VehicleType.TRUCK)).orElseThrow();
        Ticket truck2 = lot.park(new Vehicle("KA-T2", VehicleType.TRUCK)).orElseThrow();
        Check.eq("2nd truck goes to floor 1", truck2.spot().floor(), 1);
        Check.eq("no LARGE spots left → third truck rejected", lot.park(new Vehicle("KA-T3", VehicleType.TRUCK)), Optional.empty());
        Check.throwsEx("same plate can't park twice", IllegalStateException.class, () -> lot.park(new Vehicle("KA-01", VehicleType.CAR)));

        clock.advance(Duration.ofMinutes(125));
        Receipt r = lot.exit(car.id());
        Check.eq("car parked 2h05m → 3 hours × ₹40", r.amountRupees(), 120L);
        clock.advance(Duration.ofMinutes(10));
        Check.eq("bike parked 2h15m → rounded up to 3 hours × ₹10", lot.exit(bike1.id()).amountRupees(), 30L);
        Check.throwsEx("ticket can't be reused", IllegalArgumentException.class, () -> lot.exit(car.id()));
        Check.that("display board received updates: " + board, board.contains("MEDIUM=3") && board.contains("LARGE=0"));

        Check.section("Thread safety: 50 cars race for the remaining spots");
        ParkingLot busy = new ParkingLot(3, Map.of(SpotSize.MEDIUM, 10), new HourlyPricing(), clock);
        ExecutorService gates = Executors.newFixedThreadPool(8);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger parked = new AtomicInteger(), rejected = new AtomicInteger();
        Map<Spot, String> occupancy = new ConcurrentHashMap<>();
        for (int i = 0; i < 50; i++) {
            String plate = "MH-" + i;
            gates.submit(() -> {
                go.await();
                busy.park(new Vehicle(plate, VehicleType.CAR)).ifPresentOrElse(
                        t -> { parked.incrementAndGet(); if (occupancy.putIfAbsent(t.spot(), plate) != null) throw new AssertionError("double booked"); },
                        rejected::incrementAndGet);
                return null;
            });
        }
        go.countDown();
        gates.shutdown();
        gates.awaitTermination(10, TimeUnit.SECONDS);
        Check.eq("parked / rejected", parked.get() + " / " + rejected.get(), "30 / 20");
        Check.eq("no spot was double-booked", occupancy.size(), 30);
        Check.eq("free MEDIUM count is consistent", busy.free(SpotSize.MEDIUM), 0);
        Check.show("unused variables kept for the walkthrough", bike2.id() + truck.id());
        Check.summary();
    }
}
