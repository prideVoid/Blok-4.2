package org.skipass;

/**
 * Точка входа для jar и для запуска из IDE.
 * Не наследует Application, иначе выйдет ошибка "JavaFX runtime components are missing".
 */
public class Launcher {
    public static void main(String[] args) {
        SkiPassApp.main(args);
    }
}
