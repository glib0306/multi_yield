package org.hyf.farming.data;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;

import org.hyf.farming.core.Dates;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Random;

/**
 * First-run sample data. Dates are relative to the install date so the demo season stays current.
 * All agronomic text is SAMPLE content and is labelled as unapproved until an institute content editor
 * replaces it with a verified .hyfdata package (STU-01).
 */
final class Seed {
    private Seed() {}

    static final String SAMPLE_SRC = "HYF sample content summarised from public extension literature. "
            + "Not yet approved by the institute - verify before use.";

    static void run(SQLiteDatabase db) {
        fields(db);
        activities(db);
        yields(db);
        articles(db);
        chemicals(db);
        publications(db);
        products(db);
        sensors(db);
        forecasts(db);
        notices(db);
        quotes(db);
        ledger(db);
    }

    private static void ins(SQLiteDatabase db, String table, Object... kv) {
        ContentValues cv = new ContentValues();
        for (int i = 0; i < kv.length; i += 2) {
            Object v = kv[i + 1];
            String k = (String) kv[i];
            if (v == null) cv.putNull(k);
            else if (v instanceof Integer) cv.put(k, (Integer) v);
            else if (v instanceof Long) cv.put(k, (Long) v);
            else if (v instanceof Double) cv.put(k, (Double) v);
            else cv.put(k, String.valueOf(v));
        }
        db.insertOrThrow(table, null, cv);
    }

    // ------------------------------------------------------------------ farm

    private static void fields(SQLiteDatabase db) {
        String now = Dates.now();
        ins(db, "fields", "id", "F-01", "name", "Field-01", "area", 4.0, "crop", "Rice", "variety", "HY-Rice 01",
                "stage", "Tillering", "status", "ok", "planting_date", Dates.plusDays(-28), "harvest_date", Dates.plusDays(104),
                "polygon", "0.30,0.42;0.62,0.30;0.74,0.62;0.40,0.76", "updated", now);
        ins(db, "fields", "id", "F-02", "name", "Field-02", "area", 2.5, "crop", "Maize", "variety", "HY-MZ 01",
                "stage", "Vegetative", "status", "ok", "planting_date", Dates.plusDays(-35), "harvest_date", Dates.plusDays(85),
                "polygon", "0.04,0.18;0.38,0.06;0.44,0.32;0.10,0.44", "updated", now);
        ins(db, "fields", "id", "F-03", "name", "Field-03", "area", 2.1, "crop", "Soybean", "variety", "HY-SB 01",
                "stage", "Flowering", "status", "warn", "planting_date", Dates.plusDays(-48), "harvest_date", Dates.plusDays(62),
                "polygon", "0.56,0.08;0.92,0.04;0.96,0.28;0.62,0.30", "updated", now);
        ins(db, "fields", "id", "F-04", "name", "Field-04", "area", 2.0, "crop", "Vegetable", "variety", "Mixed",
                "stage", "Harvesting", "status", "ok", "planting_date", Dates.plusDays(-70), "harvest_date", Dates.plusDays(4),
                "polygon", "0.78,0.34;0.98,0.36;0.98,0.66;0.80,0.62", "updated", now);
        ins(db, "fields", "id", "F-05", "name", "Field-05", "area", 2.0, "crop", "Fallow", "variety", "-",
                "stage", "-", "status", "idle", "planting_date", null, "harvest_date", null,
                "polygon", "0.04,0.66;0.30,0.60;0.34,0.94;0.06,0.96", "updated", now);
    }

    private static void act(SQLiteDatabase db, String field, int day, String type, String desc) {
        ins(db, "activities", "field_id", field, "date", Dates.plusDays(day), "type", type, "description", desc,
                "done", day <= 0 ? 1 : 0, "created", Dates.now());
    }

    private static void activities(SQLiteDatabase db) {
        act(db, "F-01", -28, "Planting", "Transplanting, 4.0 ha, 20 x 20 cm spacing");
        act(db, "F-01", -26, "Irrigation", "Field flooded to 3 cm after transplanting");
        act(db, "F-01", -21, "Fertilization", "Basal NPK 15-15-15, 100 kg/ha");
        act(db, "F-01", -18, "Weeding", "Herbicide (pre-emergence) 1.5 L/ha per label");
        act(db, "F-01", -14, "Irrigation", "Irrigation 3 hours, 12 mm");
        act(db, "F-01", -10, "Pest & Disease Control", "Scouting: no blast lesions found");
        act(db, "F-01", -6, "Fertilization", "Urea top dressing 80 kg/ha");
        act(db, "F-01", -3, "Irrigation", "Alternate wetting and drying cycle");
        act(db, "F-01", -1, "Other", "Plant height and leaf count measured");
        act(db, "F-01", 5, "Fertilization", "Top dressing at panicle initiation (planned)");
        act(db, "F-02", -35, "Planting", "Maize sown, 75 x 25 cm");
        act(db, "F-02", -20, "Fertilization", "Side dressing urea 60 kg/ha");
        act(db, "F-02", -8, "Irrigation", "Furrow irrigation 25 mm");
        act(db, "F-02", -4, "Pest & Disease Control", "Fall armyworm scouting, 6% whorls damaged");
        act(db, "F-03", -48, "Planting", "Soybean sown with rhizobium inoculant");
        act(db, "F-03", -9, "Pest & Disease Control", "Pest scouting, pod borer eggs observed");
        act(db, "F-03", -2, "Weeding", "Hand weeding between rows");
        act(db, "F-04", -70, "Planting", "Vegetable beds transplanted");
        act(db, "F-04", -5, "Other", "Partial harvest, 1.2 t");
        act(db, "F-04", 4, "Harvest", "Final harvest (planned)");
        act(db, "F-05", 10, "Other", "Soil sampling before next season (planned)");
    }

    private static void yields(SQLiteDatabase db) {
        int y = java.time.LocalDate.now().getYear();
        double[] t = {18.7, 21.9, 25.6, 28.4};
        for (int i = 0; i < 4; i++) ins(db, "yields", "year", y - 3 + i, "tonnes", t[i]);
    }

    // ------------------------------------------------------------------ knowledge

    private static void art(SQLiteDatabase db, String title, String summary, String body, String category, String kind,
                            String crop, String tags, int year) {
        Db.addArticle(db, title, summary, body, category, kind, crop, tags, year, SAMPLE_SRC, "sample");
    }

    private static void articles(SQLiteDatabase db) {
        art(db, "Rice Blast (Magnaporthe oryzae)",
                "Fungal disease causing spindle-shaped leaf lesions and neck rot; favoured by long leaf wetness and excess nitrogen.",
                "Symptoms: leaf blast lesions are spindle or diamond shaped with grey or whitish centres and brown margins. "
                        + "Collar, node and neck blast cause the panicle to break or turn white with unfilled grain. "
                        + "Conditions: infection is favoured by long periods of leaf wetness, relative humidity above 90 percent, "
                        + "night temperatures around 20 to 26 C, drought-stressed fields and high nitrogen rates. "
                        + "Control: plant resistant varieties and certified clean seed. Apply nitrogen in split doses and avoid excess. "
                        + "Remove heavily infected leaves and destroy infected straw and stubble. Keep fields flooded where possible, since water stress increases blast. "
                        + "Where scouting finds spreading lesions, apply a registered fungicide such as tricyclazole or isoprothiolane strictly according to the label. "
                        + "Protect against neck blast with a label-approved application at late booting to early heading when the risk is high. "
                        + "Next season use resistant varieties and rotate fungicide modes of action.",
                "Plant Protection", "Crop reference", "Rice", "rice blast disease fungus lesion fungicide neck blast leaf", 2024);
        art(db, "Brown Planthopper",
                "Sap-sucking insect that causes hopperburn; outbreaks follow excess nitrogen and broad-spectrum insecticide use.",
                "Symptoms: planthoppers gather at the base of rice tillers. Heavy feeding causes yellowing, drying and circular patches of collapsed plants called hopperburn. "
                        + "They also transmit grassy stunt and ragged stunt viruses. "
                        + "Monitoring: tap several hills over a tray or water surface each week and count hoppers. "
                        + "Treat only when counts exceed the threshold set by your local extension service, which is often around 10 hoppers per hill at early stages. "
                        + "Control: grow resistant varieties, avoid excessive nitrogen and dense planting, and use alternate wetting and drying. "
                        + "Conserve natural enemies such as spiders and mirid bugs. Avoid pyrethroids and other broad-spectrum sprays that cause resurgence. "
                        + "If treatment is needed, use a selective registered insecticide aimed at the plant base, following the label.",
                "Plant Protection", "Crop reference", "Rice", "rice planthopper insect pest hopperburn threshold", 2024);
        art(db, "Sheath Blight of Rice",
                "Soil-borne fungal disease (Rhizoctonia solani) producing oval lesions on sheaths near the water line.",
                "Symptoms: oval, greenish-grey, water-soaked lesions start on the leaf sheath near the water line and grow upward with brown borders. "
                        + "In dense canopies the disease spreads from plant to plant and reduces grain filling. "
                        + "Conditions: high humidity, temperatures of 28 to 32 C, high nitrogen rates and close spacing. "
                        + "Control: use recommended spacing and balanced nitrogen, keep bunds free of weeds, and plough in or remove infected stubble. "
                        + "Where lesions reach the upper leaves before heading, apply a registered fungicide such as validamycin, hexaconazole or azoxystrobin according to the label.",
                "Plant Protection", "Crop reference", "Rice", "rice sheath blight disease fungus rhizoctonia", 2023);
        art(db, "Rice Cultivation Calendar",
                "Stage-by-stage guide from nursery to harvest for transplanted irrigated rice.",
                "Nursery: sow pre-germinated seed on raised beds. Transplant seedlings at 20 to 30 days old, two or three per hill, at about 20 x 20 cm. "
                        + "Water: keep 2 to 5 cm of water for the first weeks. Then use alternate wetting and drying, re-flooding when water falls 15 cm below the soil surface. "
                        + "Keep the field flooded from heading through flowering. "
                        + "Nutrients: split nitrogen between basal, active tillering and panicle initiation. "
                        + "Stages: tillering lasts about 15 to 45 days after transplanting, panicle initiation follows, heading comes about 30 days later, and maturity about 30 days after flowering. "
                        + "Harvest: drain the field 7 to 10 days before harvest. Harvest when 80 to 85 percent of the grains are straw coloured, then dry the grain to 14 percent moisture for storage.",
                "Grain Crops", "Crop reference", "Rice", "rice calendar cultivation transplanting tillering harvest water", 2024);
        art(db, "Nitrogen Nutrition Management",
                "Matching nitrogen supply to crop demand with split applications and leaf colour tools.",
                "Rate: rice typically needs 90 to 150 kg N per hectare depending on yield target, soil and season. "
                        + "Timing: split nitrogen into two to four doses. Avoid large late doses, which favour lodging, blast and planthoppers. "
                        + "Diagnosis: a leaf colour chart, a chlorophyll meter or an image-based dark green colour index (DGCI) can show when to top dress. "
                        + "Image indices must be calibrated for each crop, variety and lighting condition before they can estimate nitrogen status. "
                        + "Deficiency signs are pale yellow-green older leaves and poor tillering. Excess causes dark lush foliage, lodging and more disease. "
                        + "Placement: incorporate urea or place it deep to reduce volatilisation losses.",
                "Soil Science", "Scientific reference", "Rice", "nitrogen fertilizer urea topdressing dgci leaf colour deficiency", 2023);
        art(db, "Integrated Pest Management (IPM)",
                "Prevent, monitor and intervene in that order; chemicals are the last resort.",
                "Prevention: use resistant varieties, clean seed, crop rotation, field sanitation and balanced fertilisation. "
                        + "Monitoring: scout regularly, identify pests and natural enemies correctly, and record counts. "
                        + "Thresholds: act only when pest levels exceed the economic threshold set for the crop and region. "
                        + "Intervention: prefer cultural, mechanical and biological methods. If a pesticide is needed, choose a selective registered product, "
                        + "follow the label for rate, interval and pre-harvest interval, wear protective equipment, and rotate modes of action to delay resistance.",
                "Plant Protection", "General knowledge", "All", "ipm pest management threshold scouting resistance biological", 2024);
        art(db, "Drip Irrigation Setup",
                "Components, layout and maintenance of a small drip system.",
                "Components: water source, screen or disc filter, pressure regulator, mainline, sub-main and 16 mm lateral lines with emitters of 1 to 4 litres per hour. "
                        + "Layout: place laterals along crop rows. Space emitters according to soil type: closer on sandy soils, wider on clay. "
                        + "Operation: schedule irrigation from crop water use or soil moisture readings and avoid long saturating runs. "
                        + "Fertigation: inject soluble fertiliser after the filter, then flush the lines with clean water. "
                        + "Maintenance: clean filters weekly, flush laterals monthly and check emitters for clogging.",
                "Technology", "Technical reference", "Vegetable", "drip irrigation water emitter filter fertigation", 2023);
        art(db, "Soil Fertility Management",
                "Soil testing, pH correction and organic matter build-up for sustainable yields.",
                "Testing: sample the soil every two to three years at 0 to 20 cm, combining 15 to 20 cores per field. "
                        + "pH: most crops grow best at pH 6.0 to 7.0. Correct acid soils with agricultural lime based on the test result. "
                        + "Organic matter: add compost and manure, use cover crops and retain crop residues. "
                        + "Nutrients: follow the 4R approach, applying the right source at the right rate, at the right time and in the right place. "
                        + "Salinity: an electrical conductivity (EC) reading above about 2 to 4 mS/cm in the saturated extract can reduce yields of sensitive crops.",
                "Soil Science", "General knowledge", "All", "soil fertility ph lime compost organic matter ec salinity testing", 2024);
        art(db, "Maize Fall Armyworm",
                "Scouting and control of Spodoptera frugiperda in maize.",
                "Symptoms: young larvae make window-pane feeding marks. Older larvae chew ragged holes and leave sawdust-like frass in the whorl. "
                        + "Scouting: check 20 plants at each of five spots across the field twice a week during early growth. "
                        + "Action: local thresholds vary. Many guides suggest acting when around 20 percent of young plants show fresh damage. "
                        + "Control: plant early and uniformly, intercrop, and hand-pick egg masses and larvae. "
                        + "Bacillus thuringiensis biopesticides are effective on young larvae. "
                        + "Where needed, apply a registered insecticide such as emamectin benzoate or chlorantraniliprole into the whorl, following the label.",
                "Plant Protection", "Crop reference", "Maize", "maize corn armyworm pest larvae whorl insecticide", 2024);
        art(db, "Tomato Late Blight",
                "Fast-spreading disease (Phytophthora infestans) of tomato and potato in cool, wet weather.",
                "Symptoms: irregular dark water-soaked lesions on leaves, with white growth on the underside in humid conditions. "
                        + "Firm brown patches appear on the fruit. "
                        + "Conditions: cool nights, temperatures of 10 to 25 C and long leaf wetness. "
                        + "Control: grow tolerant varieties, stake and prune for airflow, use drip instead of overhead irrigation, and remove infected plants. "
                        + "When the forecast risk is high, apply registered protectant fungicides such as copper or mancozeb according to the label.",
                "Vegetables", "Crop reference", "Tomato", "tomato late blight disease phytophthora fungicide", 2023);
        art(db, "Wheat Growth Management",
                "Sowing, irrigation and nutrient timing for healthy wheat.",
                "Sowing: sow at the recommended date for your region. Use a seed rate of about 100 to 150 kg per hectare in rows 20 cm apart. "
                        + "Irrigation: crown root initiation, about 20 to 25 days after sowing, is the most critical irrigation. Flowering and grain filling come next. "
                        + "Nitrogen: apply half at sowing and the rest at the first irrigation, adjusted for soil test results. "
                        + "Monitoring: scout for rusts and aphids, recording growth stage on the Zadoks scale.",
                "Grain Crops", "Crop reference", "Wheat", "wheat sowing irrigation nitrogen rust zadoks", 2022);
        art(db, "Post-harvest Grain Storage",
                "Drying, cleaning and hermetic storage to keep grain quality.",
                "Drying: dry rice to 14 percent moisture or less and maize to 13 percent or less before storage. "
                        + "Store: clean and repair the store, remove old grain, and keep bags on pallets away from walls. "
                        + "Hermetic bags or silos limit insects without chemicals. "
                        + "Monitoring: check grain temperature and moisture every two weeks and look for weevils and moulds. "
                        + "Use stock first in, first out.",
                "Grain Crops", "General knowledge", "All", "storage post-harvest drying moisture grain weevil", 2023);
        art(db, "Weed Management in Rice",
                "Critical weed-free period and integrated control options.",
                "Critical period: keep rice weed-free during the first 30 to 40 days after transplanting. "
                        + "Cultural: level the land well and keep 3 to 5 cm of water early, which suppresses many grasses. "
                        + "Mechanical: use rotary weeders or hand weed at about 20 and 40 days. "
                        + "Chemical: pre-emergence or early post-emergence herbicides registered for rice can be used according to the label. "
                        + "Rotate herbicide groups to prevent resistance.",
                "Plant Protection", "Crop reference", "Rice", "rice weed herbicide weeding grass", 2022);
        art(db, "Soybean Flowering and Pod Fill",
                "Managing water and pests from flowering (R1) to full seed (R6).",
                "Stages: R1 begins at the first open flower, pods form at R3 and seeds fill from R5 to R6. "
                        + "Water: drought from R3 to R6 causes the largest yield losses, so irrigate if the soil dries. "
                        + "Nutrition: inoculate seed with rhizobium in new fields. Well-nodulated soybean needs little nitrogen fertiliser. "
                        + "Pests: scout for pod borers and stink bugs during pod fill and act on local thresholds.",
                "Grain Crops", "Crop reference", "Soybean", "soybean flowering pod water rhizobium pest", 2023);
        art(db, "Leaf Colour Indices (Greenness and DGCI)",
                "How RGB photos are turned into greenness and dark green colour index values, and their limits.",
                "Method: the dark green colour index (DGCI) converts the mean RGB colour of leaf pixels to hue, saturation and brightness. "
                        + "The formula is DGCI = ((H - 60) / 60 + (1 - S) + (1 - B)) / 3, which gives values from 0 to 1. Higher values mean darker green. "
                        + "Lighting: image under uniform light or with a reference colour board. Avoid shadows and specular glare. "
                        + "Limits: RGB indices are not NDVI, which needs near-infrared. "
                        + "Nitrogen status can only be estimated after calibration against laboratory or meter readings for the specific crop and variety.",
                "Technology", "Scientific reference", "All", "dgci greenness index image colour measurement nitrogen ndvi", 2024);
        art(db, "Pesticide Safety and Labels",
                "The label is the law: rates, intervals, protective equipment and storage.",
                "Before use: confirm the product is registered for the crop and pest in your country, and read the whole label. "
                        + "Protection: wear the protective equipment the label lists, such as gloves, a mask and boots. "
                        + "Intervals: respect the re-entry interval and the pre-harvest interval. "
                        + "Storage: keep products locked, in original containers, away from food and children. "
                        + "Disposal: triple-rinse containers and dispose of them as local rules require. Never mix products unless the label allows it.",
                "Agricultural Chemistry", "Pesticide manual", "All", "pesticide safety label ppe interval storage", 2024);
        art(db, "Heat Stress in Livestock",
                "Recognising and reducing heat stress in cattle using the temperature-humidity index.",
                "Signs: rapid breathing, drooling, reduced feed intake and lower milk yield. "
                        + "Index: the temperature-humidity index (THI) combines air temperature and humidity. Dairy cattle often show stress when THI exceeds about 68 to 72. "
                        + "Management: provide shade, plenty of clean water and good ventilation or fans, and feed during cooler hours. "
                        + "Call a veterinarian if animals collapse or stop eating.",
                "Livestock", "General knowledge", "Livestock", "livestock cattle heat stress thi water shade veterinary", 2023);
        art(db, "Knapsack Sprayer Calibration",
                "Measure your real application rate before spraying.",
                "Method: mark a 100 square metre area and fill the sprayer with a known volume of water. "
                        + "Spray the area at normal walking speed and pressure, then measure the volume used. "
                        + "Calculation: litres per hectare = litres used x 100. "
                        + "Adjust walking speed, nozzle or pressure until the rate matches the label recommendation. "
                        + "Check nozzles for wear and recalibrate each season.",
                "Farm Machinery", "Technical reference", "All", "sprayer calibration machinery nozzle application rate", 2022);
    }

    private static void chem(SQLiteDatabase db, String name, String cls, String mode, String targets, String crops) {
        ins(db, "chemicals", "name", name, "class", cls, "mode", mode, "targets", targets, "crops", crops,
                "restrictions", "Use only products registered in your jurisdiction. Follow label rate, interval, PPE and pre-harvest interval. This manual never overrides the approved label.",
                "jurisdiction", "Not set - verify against the national pesticide register", "revision", "Sample r0", "source", SAMPLE_SRC);
    }

    private static void chemicals(SQLiteDatabase db) {
        chem(db, "Tricyclazole", "Fungicide", "Melanin biosynthesis inhibitor (FRAC 16.1)", "Rice blast", "Rice");
        chem(db, "Isoprothiolane", "Fungicide", "Phospholipid biosynthesis inhibitor (FRAC 6)", "Rice blast", "Rice");
        chem(db, "Azoxystrobin", "Fungicide", "QoI respiration inhibitor (FRAC 11)", "Blast, sheath blight, leaf spots", "Rice, vegetables, cereals");
        chem(db, "Validamycin", "Fungicide", "Trehalase inhibitor (FRAC 26)", "Sheath blight", "Rice");
        chem(db, "Hexaconazole", "Fungicide", "DMI sterol inhibitor (FRAC 3)", "Sheath blight, rusts", "Rice, cereals");
        chem(db, "Mancozeb", "Fungicide", "Multi-site contact (FRAC M03)", "Late blight, leaf spots", "Vegetables, potato");
        chem(db, "Copper hydroxide", "Fungicide", "Multi-site contact (FRAC M01)", "Late blight, bacterial spots", "Vegetables, fruit");
        chem(db, "Emamectin benzoate", "Insecticide", "Chloride channel activator (IRAC 6)", "Caterpillars incl. fall armyworm", "Maize, vegetables");
        chem(db, "Chlorantraniliprole", "Insecticide", "Ryanodine receptor modulator (IRAC 28)", "Stem borers, armyworms", "Rice, maize");
        chem(db, "Pymetrozine", "Insecticide", "Chordotonal organ modulator (IRAC 9B)", "Planthoppers, aphids", "Rice, vegetables");
        chem(db, "Bacillus thuringiensis", "Insecticide", "Microbial midgut disruptor (IRAC 11A)", "Young caterpillars", "Maize, vegetables");
        chem(db, "Bispyribac-sodium", "Herbicide", "ALS inhibitor (HRAC 2)", "Grasses, sedges, broadleaf weeds", "Rice");
        chem(db, "Pretilachlor", "Herbicide", "VLCFA inhibitor (HRAC 15)", "Annual grasses (pre-emergence)", "Rice");
        chem(db, "Glyphosate", "Herbicide", "EPSPS inhibitor (HRAC 9)", "Non-selective burndown", "Fallow, pre-plant");
        chem(db, "Gibberellic acid", "Growth promoter", "Plant growth regulator (gibberellin)", "Germination, fruit set", "Fruit, vegetables");
    }

    private static void pub(SQLiteDatabase db, String title, String authors, String type, int yearsAgo, String publisher,
                            int pages, int pop, int licensed, String summary) {
        int year = java.time.LocalDate.now().getYear() - yearsAgo;
        ins(db, "publications", "title", title, "authors", authors, "type", type, "year", year, "publisher", publisher,
                "pages", pages, "popularity", pop, "licensed", licensed, "summary", summary,
                "published", year + "-0" + (1 + (pages % 9)) + "-15");
    }

    private static void publications(SQLiteDatabase db) {
        pub(db, "Principles of Rice Agronomy", "Institute Editorial Team", "Textbook", 3, "Agricultural Institute Press", 412, 86, 0,
                "Introductory textbook on rice physiology, water management, nutrition and crop protection.");
        pub(db, "Soil Science for Field Technicians", "Institute Editorial Team", "Textbook", 5, "Agricultural Institute Press", 298, 64, 0,
                "Soil formation, sampling, testing and fertility management for extension workers.");
        pub(db, "Field Guide to Rice Pests and Diseases", "Plant Protection Division", "Reference Book", 2, "Agricultural Institute Press", 186, 120, 0,
                "Photo-based identification keys with management notes for common rice pests and diseases.");
        pub(db, "Fertilizer Recommendation Tables", "Soil & Nutrition Unit", "Reference Book", 1, "Agricultural Institute Press", 96, 95, 0,
                "Nutrient rate tables by crop, soil class and yield target.");
        pub(db, "High-Yield Farming Quarterly - Issue 4", "HYF Editors", "Magazine", 0, "HYF", 48, 40, 1,
                "Seasonal articles, case studies and market notes. Recent issue - licensed content (billing rule pending confirmation).");
        pub(db, "High-Yield Farming Quarterly - Issue 3", "HYF Editors", "Magazine", 1, "HYF", 52, 55, 0,
                "Water-saving irrigation, sensor case studies and farmer stories.");
        pub(db, "Alternate Wetting and Drying in Practice", "Water Management Unit", "Monograph", 2, "Agricultural Institute Press", 74, 72, 0,
                "Monograph on AWD implementation, field tubes and yield/water outcomes.");
        pub(db, "Image-based Crop Measurement Methods", "Technology Unit", "Monograph", 0, "Agricultural Institute Press", 64, 33, 1,
                "Methods for greenness, DGCI, leaf area and grain counting from RGB images, with validation protocols.");
        pub(db, "Livestock Health Basics", "Veterinary Unit", "Textbook", 6, "Agricultural Institute Press", 240, 28, 0,
                "Animal health, vaccination calendars and heat stress management.");
        pub(db, "Farm Machinery Maintenance Manual", "Mechanisation Unit", "Reference Book", 4, "Agricultural Institute Press", 158, 47, 0,
                "Servicing tractors, pumps, sprayers and threshers.");
    }

    private static void prod(SQLiteDatabase db, String name, String cat, double price, String unit, int stock, String icon,
                             String specs, int monthsAgo) {
        ins(db, "products", "name", name, "category", cat, "price", price, "unit", unit, "stock", stock,
                "company", "Sample Supplier Co.", "mfg_date", Dates.plusDays(-30 * monthsAgo - 12),
                "reg_no", "REG-" + (1000 + name.length() * 37), "reg_date", Dates.plusDays(-30 * monthsAgo - 40),
                "contact", "Institute materials desk (contact to be confirmed)", "specs", specs, "icon", icon,
                "status", "approved", "mine", 0, "created", Dates.now());
    }

    private static void products(SQLiteDatabase db) {
        prod(db, "Rice Seed (HY-01)", "Seeds", 12.00, "kg", 850, "🌾", "Certified seed, germination >= 85%, purity 98%", 2);
        prod(db, "NPK Fertilizer (15-15-15)", "Fertilizers", 25.00, "bag", 320, "🧪", "Compound fertilizer, 50 kg bag", 3);
        prod(db, "Insecticide (Emamectin)", "Pesticides", 8.50, "bottle", 140, "🧴", "100 mL. Registered use only - follow label", 4);
        prod(db, "Knapsack Sprayer (16 L)", "Farm Machinery", 35.00, "unit", 45, "🚿", "16 L tank, adjustable nozzle, pressure regulator", 6);
        prod(db, "Drip Irrigation Pipe (16 mm)", "Irrigation & Water", 0.35, "meter", 5000, "💧", "16 mm lateral, emitters every 30 cm, 2 L/h", 5);
        prod(db, "Greenhouse Film (200 um)", "Tools & Equipment", 0.90, "m²", 2400, "🏠", "UV-stabilised polyethylene, 200 micron", 3);
        prod(db, "Seedling Tray (128 cells)", "Tools & Equipment", 2.80, "tray", 600, "🧱", "Reusable PP tray, 128 cells", 2);
        prod(db, "Organic Compost (25 kg)", "Fertilizers", 6.00, "bag", 410, "🪴", "Matured compost, 25 kg bag", 1);
        prod(db, "Gibberellic Acid (GA3)", "Growth Regulators", 14.00, "pack", 60, "⚗️", "Plant growth regulator - registered use only", 5);
        prod(db, "Mineral Lick Block", "Livestock Supplies", 9.50, "block", 90, "🐄", "5 kg mineral block for cattle", 2);
        prod(db, "Hermetic Storage Bag", "Packaging & Storage", 3.20, "bag", 700, "🛍️", "Multi-layer hermetic bag, 50 kg", 1);
    }

    // ------------------------------------------------------------------ sensors

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US);

    private static void sensors(SQLiteDatabase db) {
        String[][] s = {
                {"S-01", "Field-01", "Climate + soil", "92", "0.52", "0.50"},
                {"S-02", "Field-02", "Climate", "88", "0.22", "0.24"},
                {"S-03", "Greenhouse", "Climate", "95", "0.86", "0.50"},
                {"S-04", "Field-03", "Soil", "90", "0.76", "0.17"},
                {"S-05", "Field-05", "Soil pH/EC", "71", "0.18", "0.80"},
                {"S-06", "Field-04", "Light + CO2", "64", "0.88", "0.52"},
        };
        LocalDateTime now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0);
        Random r = new Random(42);
        for (String[] x : s) {
            ins(db, "sensors", "id", x[0], "name", "Node " + x[0], "location", x[1], "kind", x[2], "battery", Integer.parseInt(x[3]),
                    "x", Double.parseDouble(x[4]), "y", Double.parseDouble(x[5]),
                    "calibration", "Factory default (" + Dates.plusDays(-60) + ")",
                    "last_seen", x[0].equals("S-05") ? now.minusHours(9).format(TS) : now.format(TS));
        }
        db.beginTransaction();
        try {
            for (String[] x : s) {
                boolean offline = x[0].equals("S-05");
                double offs = r.nextDouble() * 2 - 1;
                for (int h = 24 * 7; h >= 0; h--) {
                    if (offline && h < 9) continue;
                    LocalDateTime t = now.minusHours(h);
                    double hour = t.getHour();
                    double day = Math.sin((hour - 9) / 24.0 * 2 * Math.PI);
                    double trend = (24 * 7 - h) / (24.0 * 7);
                    double temp = 24.5 + offs + 4.5 * day + trend * 1.2 + r.nextGaussian() * 0.4;
                    double rh = 82 - 10 * day + r.nextGaussian() * 2 - offs * 2;
                    double soil = 33 + trend * 3 + r.nextGaussian() * 0.6;
                    double light = Math.max(0, 68500 * Math.sin((hour - 6) / 12.0 * Math.PI)) * (0.85 + r.nextDouble() * 0.15);
                    if (hour < 6 || hour > 18) light = 0;
                    ins(db, "readings", "sensor_id", x[0], "ts", t.format(TS),
                            "temperature", round1(temp), "humidity", round1(Math.min(99, rh)), "soil_moisture", round1(soil),
                            "ph", round1(6.5 + r.nextGaussian() * 0.05), "ec", Math.round((1.28 + r.nextGaussian() * 0.03) * 100) / 100.0,
                            "light", (double) Math.round(light), "co2", (double) Math.round(415 + r.nextGaussian() * 6 + (light > 0 ? -5 : 10)),
                            "wind", round1(Math.abs(3.5 + r.nextGaussian())), "source", "Sample data");
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static double round1(double v) { return Math.round(v * 10) / 10.0; }

    // ------------------------------------------------------------------ forecasts, notices, quotes

    private static void forecasts(SQLiteDatabase db) {
        String[] cond = {"Partly cloudy", "Rain showers", "Rain showers", "Partly cloudy", "Sunny", "Cloudy", "Rain showers"};
        String[] icon = {"⛅", "🌧️", "🌧️", "⛅", "☀️", "☁️", "🌧️"};
        double[] hi = {32, 30, 29, 31, 33, 32, 30}, lo = {22, 23, 22, 23, 24, 24, 23}, rain = {0, 8, 12, 1, 0, 2, 9};
        String issued = Dates.plusDays(-1);
        for (int i = 0; i < 7; i++)
            ins(db, "forecasts", "region", "North District", "day", Dates.plusDays(i), "cond", cond[i], "icon", icon[i],
                    "hi", hi[i], "lo", lo[i], "rain", rain[i], "source", "Imported: Institute weather bulletin (sample)", "issued", issued);
        int y = java.time.LocalDate.now().getYear();
        ins(db, "bulletins", "region", "North District", "year", y, "title", "Seasonal outlook: above-normal temperature",
                "body", "Sample bulletin. Temperatures are expected to be 0.5 to 1 C above normal with near-normal rainfall. Monitor planthopper build-up.",
                "source", "Institute bulletin (sample)", "issued", Dates.plusDays(-1));
        ins(db, "bulletins", "region", "North District", "year", y, "title", "Pest alert: rice planthopper",
                "body", "Sample bulletin. Light-trap catches are rising. Scout fields weekly and avoid broad-spectrum insecticides.",
                "source", "Institute bulletin (sample)", "issued", Dates.plusDays(-6));
        ins(db, "bulletins", "region", "South District", "year", y, "title", "Rice blast risk after prolonged rain",
                "body", "Sample bulletin. Extended leaf wetness raises blast risk in susceptible varieties. Check for lesions.",
                "source", "Institute bulletin (sample)", "issued", Dates.plusDays(-12));
        ins(db, "bulletins", "region", "North District", "year", y - 1, "title", "Season review and yield summary",
                "body", "Sample bulletin. Average rice yield rose 8% over the previous season, helped by better water management.",
                "source", "Institute bulletin (sample)", "issued", (y - 1) + "-11-20");
    }

    private static void notices(SQLiteDatabase db) {
        ins(db, "notices", "title", "Welcome to High-Yield Farming", "body",
                "This offline edition works with no internet connection. Knowledge, forecasts and catalogs are updated by importing signed packages from your institute.",
                "source", "Local (app)", "date", Dates.today(), "read", 0);
        ins(db, "notices", "title", "Sample data loaded", "body",
                "Fields, sensors, forecasts and articles are sample data for demonstration. Replace them by importing your institute's packages.",
                "source", "Local (app)", "date", Dates.today(), "read", 0);
    }

    private static void quote(SQLiteDatabase db, String region, String text, String author, String source, String year) {
        ins(db, "quotes", "region", region, "text", text, "author", author, "source", source, "year", year);
    }

    private static void quotes(SQLiteDatabase db) {
        quote(db, "Asia", "The ultimate goal of farming is not the growing of crops, but the cultivation and perfection of human beings.",
                "Masanobu Fukuoka", "The One-Straw Revolution", "1975");
        quote(db, "Asia", "The people regard food as heaven.", "Chinese saying", "recorded in Sima Qian, Records of the Grand Historian", "c. 94 BC");
        quote(db, "Europe", "Whoever could make two ears of corn, or two blades of grass, to grow upon a spot of ground where only one grew before, would deserve better of mankind.",
                "Jonathan Swift", "Gulliver's Travels", "1726");
        quote(db, "Europe", "Relentless toil conquers all.", "Virgil", "Georgics, Book I", "29 BC");
        quote(db, "Other regions", "If you desire peace, cultivate justice, but at the same time cultivate the fields to produce more bread; otherwise there will be no peace.",
                "Norman Borlaug", "Nobel Lecture", "1970");
        quote(db, "Other regions", "Agriculture is our wisest pursuit, because it will in the end contribute most to real wealth, good morals, and happiness.",
                "Thomas Jefferson", "Letter to George Washington", "1787");
    }

    private static void ledger(SQLiteDatabase db) {
        ins(db, "ledger", "ts", Dates.plusDays(-20) + " 09:00", "amount", 150.0, "description", "Voucher top-up (sample)",
                "serial", "SAMPLE-0001", "status", "reconciled");
        ins(db, "ledger", "ts", Dates.plusDays(-8) + " 14:10", "amount", -30.0, "description", "Expert consultation fee (sample)",
                "serial", "SAMPLE-0002", "status", "provisional");
    }
}
