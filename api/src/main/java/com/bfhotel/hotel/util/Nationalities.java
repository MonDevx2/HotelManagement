package com.bfhotel.hotel.util;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The countries a guest can choose, by the three-letter codes of the TM30 file. */
public final class Nationalities {
    private Nationalities() {}

    public record Nationality(String code, String nameTh, String nameEn) {}

    // Territories without a passport of their own. Immigration's list leaves them out.
    private static final Set<String> NOT_LISTED = Set.of(
            "ALA", "ATA", "ATF", "BES", "BLM", "BVT", "CCK", "CUW", "CXR", "ESH", "FLK", "FRO", "GGY", "GLP", "GUF",
            "HMD", "IMN", "IOT", "JEY", "MAF", "MNP", "MTQ", "MYT", "NFK", "PCN", "PYF", "REU", "SGS", "SHN", "SJM",
            "SPM", "SXM", "TKL", "UMI", "WLF");

    public static final List<Nationality> ALL = Stream.of(Locale.getISOCountries())
            .map(country -> Locale.of("", country))
            .filter(l -> !NOT_LISTED.contains(l.getISO3Country()))
            .map(l -> new Nationality(l.getISO3Country(),
                    l.getDisplayCountry(Locale.forLanguageTag("th")), l.getDisplayCountry(Locale.ENGLISH)))
            .sorted(Comparator.comparing(Nationality::nameEn))
            .toList();

    private static final Map<String, Nationality> BY_CODE =
            ALL.stream().collect(Collectors.toMap(Nationality::code, n -> n));

    public static boolean isKnown(String code) {
        return code != null && BY_CODE.containsKey(code);
    }
}
