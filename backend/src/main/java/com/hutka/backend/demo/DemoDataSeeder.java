package com.hutka.backend.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hutka.backend.auth.User;
import com.hutka.backend.auth.UserRepository;
import com.hutka.backend.auth.enums.VerificationStatus;
import com.hutka.backend.car.Car;
import com.hutka.backend.car.CarRepository;
import com.hutka.backend.car.enums.BookingMode;
import com.hutka.backend.car.enums.CarStatus;
import com.hutka.backend.car.enums.FuelType;
import com.hutka.backend.car.enums.ModerationStatus;
import com.hutka.backend.car.enums.Transmission;
import com.hutka.backend.uploads.LocalUploadStore;
import com.hutka.backend.uploads.UploadFolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Наполняет базу демо-данными для разработки: партнёры и 30 одобренных машин с настоящими фото.
 * Включается только свойством app.demo.seed-enabled=true; после первого запуска выключите его.
 *
 * Фото берутся из папки app.demo.photos-dir (по умолчанию ./seed-photos): для каждой модели своя подпапка
 * seed-photos/&lt;photoSet&gt;/ (jpg, jpeg, png), имена подпапок перечислены в demo/cars-seed.json. Каждый файл проходит тот же
 * конвейер, что и обычная загрузка (сжатие, ключ cars/ГГГГ-ММ/uuid.jpg, раздача через /files/**). Машина без фото не создаётся.
 * Повторный запуск безопасен: уже созданные машины (по номеру и партнёру) пропускаются, фото для них заново не загружаются.
 * Работает с app.uploads.mode=local; URL фото строится от app.uploads.local.backend-base-url.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.demo.seed-enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final String SEED_RESOURCE = "demo/cars-seed.json";
    private static final int MIN_PASSWORD_LENGTH = 8;
    /** Столько фото требует API при создании машины (CreateCarRequest); меньше — предупреждение, но машина создаётся. */
    private static final int RECOMMENDED_PHOTOS = 5;
    private static final Set<String> IMAGE_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png");
    /** Буквы белорусских номеров: как в латинском алфавите, так и в кириллице совпадающие по начертанию. */
    private static final String PLATE_LETTERS = "ABEIKMHOPCTX";
    /** Расписание для части машин: будни 07:00-23:00, выходные 09:00-24:00 (формат AvailabilityScheduleParser). */
    private static final String LIMITED_SCHEDULE = "{\"mon\":[{\"from\":\"07:00\",\"to\":\"23:00\"}],\"tue\":[{\"from\":\"07:00\",\"to\":\"23:00\"}],"
            + "\"wed\":[{\"from\":\"07:00\",\"to\":\"23:00\"}],\"thu\":[{\"from\":\"07:00\",\"to\":\"23:00\"}],\"fri\":[{\"from\":\"07:00\",\"to\":\"23:00\"}],"
            + "\"sat\":[{\"from\":\"09:00\",\"to\":\"24:00\"}],\"sun\":[{\"from\":\"09:00\",\"to\":\"24:00\"}]}";

    public record SeedPartner(String key, String firstName, String lastName, String phone) {}

    public record SeedCar(String partner, String photoSet, String make, String model, int year, int mileageKm,
                          FuelType fuelType, Transmission transmission, int seats, String bodyType,
                          String address, double latitude, double longitude, BigDecimal pricePerHour,
                          String description, BookingMode bookingMode) {}

    public record Seed(List<SeedPartner> partners, List<SeedCar> cars) {}

    private final UserRepository users;
    private final CarRepository cars;
    private final LocalUploadStore uploads;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    @Value("${app.demo.photos-dir:./seed-photos}")
    private String photosDir;

    @Value("${app.demo.partner-password:}")
    private String partnerPassword;

    @Value("${app.demo.email-domain:hutka.test}")
    private String emailDomain;

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (partnerPassword == null || partnerPassword.length() < MIN_PASSWORD_LENGTH) {
            log.warn("Демо-данные не созданы: app.demo.partner-password пуст или короче {} символов", MIN_PASSWORD_LENGTH);
            return;
        }
        Path photosRoot = Path.of(photosDir).toAbsolutePath().normalize();
        if (!Files.isDirectory(photosRoot)) {
            log.warn("Демо-данные не созданы: нет папки с фото {} (app.demo.photos-dir)", photosRoot);
            return;
        }
        Seed seed;
        try (InputStream in = new ClassPathResource(SEED_RESOURCE).getInputStream()) {
            seed = objectMapper.readValue(in, Seed.class);
        }

        Map<String, User> partners = ensurePartners(seed.partners());
        Map<String, List<String>> photoCache = new HashMap<>();
        Set<String> missingSets = new HashSet<>();
        int created = 0;
        int existing = 0;
        int skipped = 0;

        for (int i = 0; i < seed.cars().size(); i++) {
            SeedCar c = seed.cars().get(i);
            User partner = partners.get(c.partner());
            if (partner == null) {
                log.warn("Машина {} {}: партнёр '{}' не описан в {}, пропуск", c.make(), c.model(), c.partner(), SEED_RESOURCE);
                skipped++;
                continue;
            }
            String plate = plate(i);
            boolean already = cars.findByPartnerId(partner.getId()).stream().anyMatch((x) -> plate.equals(x.getPlateNumber()));
            if (already) {
                existing++;
                continue;
            }
            List<String> photos = photoCache.computeIfAbsent(c.photoSet(), (set) -> importPhotos(photosRoot.resolve(set), set));
            if (photos.isEmpty()) {
                missingSets.add(c.photoSet());
                skipped++;
                continue;
            }
            cars.save(buildCar(c, partner, plate, i, photos));
            created++;
        }

        log.info("Демо-данные: создано машин {}, уже были {}, пропущено {}", created, existing, skipped);
        if (!missingSets.isEmpty()) {
            log.warn("Нет фото для наборов {}: положите jpg/png в {}/<набор>/ и перезапустите", missingSets, photosRoot);
        }
        log.warn("Отключите app.demo.seed-enabled. Демо-партнёры: demo.<p1..p6>@{}", emailDomain);
    }

    private Map<String, User> ensurePartners(List<SeedPartner> seedPartners) {
        Map<String, User> byKey = new HashMap<>();
        int n = 0;
        for (SeedPartner p : seedPartners) {
            String email = ("demo." + p.key() + "@" + emailDomain).toLowerCase(Locale.ROOT);
            User user = users.findByEmail(email).orElseGet(() -> users.save(User.builder()
                    .firstName(p.firstName())
                    .lastName(p.lastName())
                    .email(email)
                    .emailVerified(true)
                    .phone(p.phone())
                    .birthDate(LocalDate.of(1980 + (p.key().hashCode() & 7), 1 + (p.key().hashCode() & 7), 10))
                    .passwordHash(passwordEncoder.encode(partnerPassword))
                    .verificationStatus(VerificationStatus.verified)
                    .licenseNumber("DEMO-" + p.key().toUpperCase(Locale.ROOT))
                    .licenseIssueDate(LocalDate.of(2010, 6, 1))
                    .partner(true)
                    .build()));
            byKey.put(p.key(), user);
            n++;
        }
        log.info("Демо-партнёров: {}", n);
        return byKey;
    }

    /** Загружает все картинки набора в хранилище; пустой список, если папки нет или в ней нет картинок. */
    private List<String> importPhotos(Path dir, String set) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(Files::isRegularFile).filter((f) -> hasImageExtension(f)).sorted().toList();
        } catch (IOException e) {
            log.warn("Набор {}: не удалось прочитать папку {}: {}", set, dir, e.getMessage());
            return List.of();
        }
        List<String> urls = new ArrayList<>();
        for (Path f : files) {
            try {
                urls.add(uploads.importPhoto(UploadFolder.cars, Files.readAllBytes(f)));
            } catch (Exception e) {
                log.warn("Набор {}: файл {} пропущен ({})", set, f.getFileName(), e.getMessage());
            }
        }
        if (!urls.isEmpty() && urls.size() < RECOMMENDED_PHOTOS) {
            log.warn("Набор {}: фото {} из рекомендуемых {}", set, urls.size(), RECOMMENDED_PHOTOS);
        }
        return urls;
    }

    private static boolean hasImageExtension(Path f) {
        String name = f.getFileName().toString().toLowerCase(Locale.ROOT);
        return IMAGE_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    private static Car buildCar(SeedCar c, User partner, String plate, int index, List<String> photos) {
        return Car.builder()
                .partnerId(partner.getId())
                .make(c.make())
                .model(c.model())
                .year(c.year())
                .plateNumber(plate)
                .mileageKm(c.mileageKm())
                .fuelType(c.fuelType())
                .transmission(c.transmission())
                .seats(c.seats())
                .bodyType(c.bodyType())
                .address(c.address())
                .latitude(BigDecimal.valueOf(c.latitude()))
                .longitude(BigDecimal.valueOf(c.longitude()))
                .pricePerHour(c.pricePerHour())
                .description(c.description())
                .photos(new ArrayList<>(photos))
                .techPassportNumber(String.format("DEMO-TP-%06d", 100000 + index))
                .insurancePolicyNumber(String.format("DEMO-INS-%06d", 200000 + index))
                .inspectionExpiryDate(LocalDate.now().plusMonths(3 + (index * 5L) % 15))
                .availabilitySchedule(index % 6 == 5 ? LIMITED_SCHEDULE : null)
                .bookingMode(c.bookingMode())
                .moderationStatus(ModerationStatus.approved)
                .status(CarStatus.available)
                .build();
    }

    /** Номер вида «1234 AB-7»: цифры и буквы зависят от индекса, поэтому уникальны и повторяемы между запусками. */
    static String plate(int index) {
        int digits = 1000 + (index * 733) % 9000;
        char a = PLATE_LETTERS.charAt(index % PLATE_LETTERS.length());
        char b = PLATE_LETTERS.charAt((index / PLATE_LETTERS.length() + index * 5 + 3) % PLATE_LETTERS.length());
        int region = 1 + index % 7;
        return String.format("%04d %c%c-%d", digits, a, b, region);
    }
}
