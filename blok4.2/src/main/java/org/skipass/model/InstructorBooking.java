package org.skipass.model;

/** Заказ инструктора на определённое число часов (элемент списка опций подписки). */
public class InstructorBooking {

    private final Instructor instructor;
    private final int hours;

    public InstructorBooking(Instructor instructor, int hours) {
        if (instructor == null) {
            throw new IllegalArgumentException("Инструктор не может быть null");
        }
        if (hours <= 0) {
            throw new IllegalArgumentException("Количество часов должно быть больше 0");
        }
        this.instructor = instructor;
        this.hours = hours;
    }

    public Instructor getInstructor() {
        return instructor;
    }

    public int getHours() {
        return hours;
    }

    public double getTotalCost() {
        return instructor.getCost() * hours;
    }

    @Override
    public String toString() {
        return instructor.getName() + " x " + hours + "ч";
    }
}
