package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Promotion;
import com.bfhotel.hotel.domain.RoomType;
import com.bfhotel.hotel.domain.SeasonalRate;
import com.bfhotel.hotel.repository.PromotionRepository;
import com.bfhotel.hotel.repository.SeasonalRateRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class PricingService {
    static final int MAX_NIGHTS = 90;
    private final BigDecimal taxRate;
    private final SeasonalRateRepository seasonalRateRepo;
    private final PromotionRepository promotionRepo;
    private final Clock clock;

    public PricingService(@Value("${app.hotel.tax-rate:0.07}") double taxRate,
                          SeasonalRateRepository seasonalRateRepo,
                          PromotionRepository promotionRepo,
                          Clock clock) {
        this.taxRate = BigDecimal.valueOf(taxRate);
        this.seasonalRateRepo = seasonalRateRepo;
        this.promotionRepo = promotionRepo;
        this.clock = clock;
    }

    public record QuoteResult(
            int nights,
            BigDecimal baseNightlyRate,
            BigDecimal averageNightlyRate,
            BigDecimal baseSubtotal,
            BigDecimal roomSubtotal,
            BigDecimal seasonalAdjustment,
            List<String> appliedSeasons,
            String promoCode,
            String promoName,
            BigDecimal discountAmount,
            String promoError,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            Promotion matchedPromo
    ) {}

    public QuoteResult calculateQuote(RoomType rt, LocalDate checkIn, LocalDate checkOut, String promoCode) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน");
        }
        int nights = (int) ChronoUnit.DAYS.between(checkIn, checkOut);
        if (nights > MAX_NIGHTS) {
            throw new IllegalArgumentException("จองได้ครั้งละไม่เกิน " + MAX_NIGHTS + " คืน");
        }
        List<SeasonalRate> activeSeasons = seasonalRateRepo.findByActiveTrueOrderByStartDateAsc();

        BigDecimal baseSubtotal = rt.getBasePrice().multiply(BigDecimal.valueOf(nights)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal roomSubtotal = BigDecimal.ZERO;
        Set<String> appliedSeasons = new LinkedHashSet<>();

        for (int i = 0; i < nights; i++) {
            LocalDate stayNight = checkIn.plusDays(i);
            SeasonalRate season = seasonFor(activeSeasons, rt, stayNight);
            if (season != null) {
                appliedSeasons.add(season.getName() + " (×" + season.getPriceMultiplier().stripTrailingZeros().toPlainString() + ")");
            }
            roomSubtotal = roomSubtotal.add(nightPrice(rt, season));
        }

        BigDecimal seasonalAdjustment = roomSubtotal.subtract(baseSubtotal);
        BigDecimal avgNightly = roomSubtotal.divide(BigDecimal.valueOf(nights), 2, RoundingMode.HALF_UP);

        BigDecimal discount = BigDecimal.ZERO;
        String appliedPromoCode = null;
        String promoName = null;
        String promoError = null;
        Promotion matchedPromo = null;

        if (promoCode != null && !promoCode.isBlank()) {
            String trimmed = promoCode.trim().toUpperCase();
            Optional<Promotion> opt = promotionRepo.findByCodeIgnoreCase(trimmed);
            if (opt.isEmpty() || !opt.get().isActive()) {
                promoError = "ไม่พบโค้ดส่วนลด " + trimmed;
            } else {
                Promotion p = opt.get();
                LocalDate today = LocalDate.now(clock);
                if (today.isBefore(p.getValidFrom()) || today.isAfter(p.getValidTo())) {
                    promoError = "โค้ดส่วนลด " + trimmed + " หมดอายุหรือยังไม่เริ่มใช้งาน";
                } else if (nights < p.getMinNights()) {
                    promoError = "โค้ด " + trimmed + " ใช้ได้เมื่อเข้าพักอย่างน้อย " + p.getMinNights() + " คืน";
                } else if (p.getMaxUses() != null && p.getUsedCount() >= p.getMaxUses()) {
                    promoError = "โค้ด " + trimmed + " ถูกใช้งานครบจำนวนแล้ว";
                } else {
                    if (p.getDiscountType() == Enums.DiscountType.PERCENT) {
                        discount = roomSubtotal.multiply(p.getDiscountValue())
                                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                    } else {
                        discount = p.getDiscountValue().setScale(2, RoundingMode.HALF_UP);
                    }
                    if (discount.compareTo(roomSubtotal) > 0) discount = roomSubtotal;
                    appliedPromoCode = p.getCode();
                    promoName = p.getName();
                    matchedPromo = p;
                }
            }
        }

        BigDecimal taxable = roomSubtotal.subtract(discount).max(BigDecimal.ZERO);
        BigDecimal tax = taxable.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax);

        return new QuoteResult(
                nights,
                rt.getBasePrice(),
                avgNightly,
                baseSubtotal,
                roomSubtotal,
                seasonalAdjustment,
                new ArrayList<>(appliedSeasons),
                appliedPromoCode,
                promoName,
                discount,
                promoError,
                tax,
                total,
                matchedPromo
        );
    }

    /** Today's price of each night from checkIn up to checkOut, before discounts and VAT. */
    public Map<LocalDate, BigDecimal> nightPrices(RoomType rt, LocalDate checkIn, LocalDate checkOut) {
        List<SeasonalRate> seasons = seasonalRateRepo.findByActiveTrueOrderByStartDateAsc();
        Map<LocalDate, BigDecimal> prices = new LinkedHashMap<>();
        for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
            prices.put(night, nightPrice(rt, seasonFor(seasons, rt, night)));
        }
        return prices;
    }

    /** The highest season that raises the price of this night, or null. */
    private static SeasonalRate seasonFor(List<SeasonalRate> seasons, RoomType rt, LocalDate night) {
        SeasonalRate best = null;
        for (SeasonalRate sr : seasons) {
            boolean matchesType = sr.getRoomType() == null || sr.getRoomType().getId().equals(rt.getId());
            boolean matchesDate = !night.isBefore(sr.getStartDate()) && !night.isAfter(sr.getEndDate());
            BigDecimal beat = best == null ? BigDecimal.ONE : best.getPriceMultiplier();
            if (matchesType && matchesDate && sr.getPriceMultiplier().compareTo(beat) > 0) best = sr;
        }
        return best;
    }

    private static BigDecimal nightPrice(RoomType rt, SeasonalRate season) {
        BigDecimal multiplier = season == null ? BigDecimal.ONE : season.getPriceMultiplier();
        return rt.getBasePrice().multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
    }

    public Map<String, Object> toResponseMap(QuoteResult q, RoomType rt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("roomTypeId", rt.getId());
        m.put("roomTypeName", rt.getName());
        m.put("nights", q.nights());
        m.put("baseNightlyRate", q.baseNightlyRate());
        m.put("averageNightlyRate", q.averageNightlyRate());
        m.put("baseSubtotal", q.baseSubtotal());
        m.put("roomSubtotal", q.roomSubtotal());
        m.put("seasonalAdjustment", q.seasonalAdjustment());
        m.put("appliedSeasons", q.appliedSeasons());
        m.put("promoCode", q.promoCode());
        m.put("promoName", q.promoName());
        m.put("discountAmount", q.discountAmount());
        m.put("promoError", q.promoError());
        m.put("taxAmount", q.taxAmount());
        m.put("totalAmount", q.totalAmount());
        return m;
    }
}
