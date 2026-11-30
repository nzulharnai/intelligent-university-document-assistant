package com.university.docassistant.entity;

/**
 * US-17: the four sections every syllabus must have, in the order they are shown. {@code title} names the section for
 * people, {@code hint} says what to add when it is missing; both are shown as is in the site and the notification.
 */
public enum SyllabusSection {
    CONTACTS("Контакты преподавателя",
            "Добавьте раздел «Контакты преподавателя»: e-mail или телефон, кабинет и часы консультаций (office hours)."),
    GRADING("Политика оценивания",
            "Добавьте раздел «Политика оценивания»: из чего складывается итоговая оценка (доли в % или баллы за каждый "
                    + "вид работы), правила пересдачи и поздней сдачи."),
    SCHEDULE("Календарный план по неделям",
            "Добавьте календарный план: темы курса по неделям («Неделя 1. …», «Неделя 2. …»)."),
    LITERATURE("Список литературы",
            "Добавьте раздел «Литература»: основные и дополнительные учебники, статьи или ссылки на ресурсы.");

    private final String title;
    private final String hint;

    SyllabusSection(String title, String hint) {
        this.title = title;
        this.hint = hint;
    }

    public String title() {
        return title;
    }

    public String hint() {
        return hint;
    }
}
