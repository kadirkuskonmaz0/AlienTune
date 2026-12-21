package com.alientune.model;

/**
 * Target flight style / tuning profile preset.
 */
public enum FlightStyle {
    SMOOTH("Smooth", "SİNEMATİK / YUMUŞAK",
            "Düşük sarsıntı, yumuşak gaz eğrisi ve akıcı kamera hareketleri için."),
    FREESTYLE("Freestyle", "DENGELİ / TEPKİSEL",
            "Hızlı yön değişimi, kontrollü dönüş ve güçlü propwash sönümlemesi."),
    RACE("Race", "YÜKSEK TEPKİ / HIZ",
            "Maksimum keskinlik, minimum filtre gecikmesi ve agresif manevra tepkisi.");

    private final String displayName;
    private final String tag;
    private final String description;

    FlightStyle(String displayName, String tag, String description) {
        this.displayName = displayName;
        this.tag = tag;
        this.description = description;
    }

    public String getDisplayName() { return displayName; }
    public String getTag() { return tag; }
    public String getDescription() { return description; }
}
