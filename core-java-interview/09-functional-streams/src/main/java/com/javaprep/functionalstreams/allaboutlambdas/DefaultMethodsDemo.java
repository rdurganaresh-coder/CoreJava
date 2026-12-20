package com.javaprep.functionalstreams.allaboutlambdas;

import com.javaprep.common.Check;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Patient;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * AllAboutLambdas, part 2: Java 8 interfaces (default and static methods) and the three rules that
 * resolve conflicts between them.
 *
 * <p>Ported from {@code interfaces} (Diner, DinerImpl, InheritanceRules, InheritanceRules2,
 * InheritingBehaviour, Interfaces) and {@code newfeatures/Component}.
 */
public class DefaultMethodsDemo {

    // ---- interfaces/Diner + DinerImpl ----
    @FunctionalInterface
    interface Diner {
        String order(String order);                                    // the single abstract method
        default String getCoffee() { return "Cappuccino"; }
        default String getIndianBreakfast() { return "Idly, Sambar and a Dosa"; }
        default String getEnglishBreakfast() { return "Eggs, Sausages, Beans and a Toast"; }
        static String payBill(double amount) { return "Thank you for your custom, see you next time!"; }
    }

    static class DinerImpl implements Diner {
        @Override public String order(String order) { return getCoffee() + " with " + getEnglishBreakfast(); }
        String order(String order, Diner lambda) { return lambda.order(order); }   // behaviour passed in
    }

    // ---- newfeatures/Component ----
    interface Component {
        String getName();
        default String getDefaultName() { return "Default Component"; }
        static String getRegion() { return "United Kingdom"; }
    }

    // ---- interfaces/InheritanceRules: two unrelated interfaces with the same default ----
    interface Doctor { default String operate(Patient p) { return "Patient is being operated by a general physician"; } }
    interface Surgeon { default String operate(Patient p) { return "Patient is being operated by a specialist"; } }

    // class Hospital implements Doctor, Surgeon { }   ← compile error: inherits unrelated defaults for operate(Patient)

    static class Hospital1 implements Doctor, Surgeon {                // rule 3a: override with your own body
        @Override public String operate(Patient p) { return "Patient operated"; }
    }

    static class Hospital2 implements Doctor, Surgeon {                // rule 3b: pick one with X.super
        @Override public String operate(Patient p) { return Doctor.super.operate(p); }
    }

    // ---- interfaces/InheritanceRules2: the more specific sub-interface wins ----
    interface Specialist { default String operate(Patient p) { return "Patient is being operated by a specialist"; } }
    interface GeneralPhysician extends Specialist {
        @Override default String operate(Patient p) { return "Patient is being operated by a general physician"; }
    }
    static class Hospital3 implements GeneralPhysician, Specialist { }  // compiles: no override needed

    // ---- "class wins": a superclass method beats any interface default ----
    static class Clinic { public String operate(Patient p) { return "Clinic's own method"; } }
    static class Hospital4 extends Clinic implements Doctor { }

    // ---- interfaces/InheritingBehaviour: combine defaults from several interfaces ----
    interface Engine { default String make() { return "DEFAULT MAKE"; } }
    interface Vehicle { default String model() { return "DEFAULT MODEL"; } }
    static class Car implements Engine, Vehicle {
        String getMakeAndModel() { return Engine.super.make() + ":" + Vehicle.super.model(); }
    }

    // ---- interfaces/Interfaces: lambdas need exactly one abstract method ----
    @FunctionalInterface interface Hospital { String admit(Patient patient); }
    interface Factory { Car create(int id); }                          // no annotation, still functional
    // Adding a second abstract method to Factory (e.g. boolean scrap(int id)) breaks every lambda that targets it.

    public static void main(String[] args) {
        Patient patient = new Patient(7, 5);

        Check.section("1. Default and static methods (Diner)");
        DinerImpl impl = new DinerImpl();
        Check.eq("class inherits the defaults", impl.order("Breakfast"), "Cappuccino with Eggs, Sausages, Beans and a Toast");
        Diner lambdaDiner = s -> "Breakfast on its way for " + s;
        Check.eq("lambda implements only order(); defaults come along", lambdaDiner.order("Mr Harry") + " + " + lambdaDiner.getCoffee(),
                "Breakfast on its way for Mr Harry + Cappuccino");
        Check.eq("behaviour passed as an argument", impl.order("Mr Harry", lambdaDiner), "Breakfast on its way for Mr Harry");
        Check.eq("static method called on the interface name", Diner.payBill(24.50), "Thank you for your custom, see you next time!");
        boolean inherited = Arrays.stream(DinerImpl.class.getMethods()).map(Method::getName).anyMatch("payBill"::equals);
        Check.eq("static interface methods are NOT inherited by implementers", inherited, false);

        Check.section("2. Static + default in one interface (Component)");
        Component c = () -> "Engine";
        Check.eq("abstract via lambda", c.getName(), "Engine");
        Check.eq("default via the instance", c.getDefaultName(), "Default Component");
        Check.eq("static via Component.getRegion()", Component.getRegion(), "United Kingdom");

        Check.section("3. Resolving conflicts (InheritanceRules, InheritanceRules2)");
        Check.eq("rule 1, class wins over an interface default", new Hospital4().operate(patient), "Clinic's own method");
        Check.eq("rule 2, sub-interface wins (GeneralPhysician extends Specialist)", new Hospital3().operate(patient),
                "Patient is being operated by a general physician");
        Check.eq("rule 3a, unrelated defaults: override it yourself", new Hospital1().operate(patient), "Patient operated");
        Check.eq("rule 3b, …or choose one with Doctor.super.operate()", new Hospital2().operate(patient),
                "Patient is being operated by a general physician");

        Check.section("4. Inheriting behaviour from several interfaces (InheritingBehaviour)");
        Check.eq("Engine.super.make() + Vehicle.super.model()", new Car().getMakeAndModel(), "DEFAULT MAKE:DEFAULT MODEL");

        Check.section("5. Functional interfaces in the book's hospital model (Interfaces)");
        Hospital general = p -> "General ward admitted patient " + p.id();
        Hospital emergency = p -> p.isSerious() ? "A&E for patient " + p.id() : "General ward";
        Factory factory = id -> new Car();
        Check.eq("general admittance", general.admit(patient), "General ward admitted patient 7");
        Check.eq("emergency admittance (serious factor 5 > 3)", emergency.admit(patient), "A&E for patient 7");
        Check.eq("Factory works without @FunctionalInterface", factory.create(1).getMakeAndModel(), "DEFAULT MAKE:DEFAULT MODEL");
        Check.eq("…but the annotation makes the compiler enforce it", Factory.class.isAnnotationPresent(FunctionalInterface.class), false);
        Check.summary();
    }
}
