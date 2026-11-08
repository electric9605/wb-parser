package com.example.parser.model;

public enum ParseStatus {
    PENDING,              // Задача ожидает выполнения
    RUNNING,              // Задача выполняется
    COMPLETED,            // Все отзывы успешно обработаны
    PARTIALLY_COMPLETED,  // Часть отзывов обработана, часть нет
    FAILED                // Задача завершилась с ошибкой
}