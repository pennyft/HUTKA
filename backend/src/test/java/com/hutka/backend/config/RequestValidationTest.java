package com.hutka.backend.config;

import com.hutka.backend.adminapi.AdminSettingsController;
import com.hutka.backend.adminapi.AdminPddQuestionController;
import com.hutka.backend.adminapi.service.AdminPddQuestionService;
import com.hutka.backend.adminapi.service.AdminSettingsService;
import com.hutka.backend.auth.AuthController;
import com.hutka.backend.auth.UserController;
import com.hutka.backend.auth.service.AuthService;
import com.hutka.backend.auth.service.UserService;
import com.hutka.backend.booking.BookingController;
import com.hutka.backend.booking.agreement.AgreementService;
import com.hutka.backend.booking.service.BookingService;
import com.hutka.backend.car.service.CarService;
import com.hutka.backend.grouptrips.GroupTripController;
import com.hutka.backend.grouptrips.service.GroupTripChatService;
import com.hutka.backend.grouptrips.service.GroupTripService;
import com.hutka.backend.partner.PartnerBankDetailsController;
import com.hutka.backend.partner.PartnerCarController;
import com.hutka.backend.partner.service.PartnerBankDetailsService;
import com.hutka.backend.partner.service.PartnerIncomeService;
import com.hutka.backend.pddtest.PddTestController;
import com.hutka.backend.pddtest.service.PddTestService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RequestValidationTest {

    private static AnnotationConfigWebApplicationContext context;
    private static MockMvc mvc;

    @BeforeAll
    static void createMvc() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(MvcConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterAll
    static void closeContext() {
        context.close();
    }

    @Test
    void invalidMemberTypeIdentifiesTheNestedField() throws Exception {
        mvc.perform(post("/pddtest/attempts").contentType(MediaType.APPLICATION_JSON).content("""
                {"attemptId":"22e9ba33-1487-45b0-ae82-ddc69eb5774d",
                 "answers":[{"questionId":"07fc535b-249a-4f2b-ad11-be0eb2da9b52","answerIndex":1.7}]}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['fields']['answers[0].answerIndex']").value("Введите целое число"));
    }

    @Test
    void nullPddEntryIdentifiesTheListItem() throws Exception {
        mvc.perform(post("/pddtest/attempts").contentType(MediaType.APPLICATION_JSON).content("""
                {"attemptId":"22e9ba33-1487-45b0-ae82-ddc69eb5774d","answers":[null]}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['fields']['answers[0]']").isString());
    }

    @Test
    void allowsAnUnansweredPddAttempt() throws Exception {
        mvc.perform(post("/pddtest/attempts").contentType(MediaType.APPLICATION_JSON).content("""
                {"attemptId":"22e9ba33-1487-45b0-ae82-ddc69eb5774d","answers":[]}
                """))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsNumericBankCardInput() throws Exception {
        mvc.perform(put("/partner/payout-details").contentType(MediaType.APPLICATION_JSON).content("""
                {"cardNumber":4111111111111111,"holderName":"Anna Novak"}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.cardNumber").value("Введите текст"));
    }

    @Test
    void validatesPhoneOnlyWhenSuppliedInProfilePatch() throws Exception {
        mvc.perform(patch("/users/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+375-29-123-45-6\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phone").isString());
        mvc.perform(patch("/users/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Анна\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/users/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+48 123 456 789\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsPasswordThatExceedsBcryptByteLimit() throws Exception {
        mvc.perform(post("/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content("""
                {"token":"eec6b8b5-e1b1-4ede-af7d-9f385502489f","newPassword":"%s"}
                """.formatted("я".repeat(37))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.newPassword").isString());
    }

    @Test
    void reportsInvalidQueryInputByName() throws Exception {
        mvc.perform(post("/auth/resend-code").queryParam("email", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.email").isString());
    }

    @Test
    void rejectsRoundingAdminCommissionSilently() throws Exception {
        mvc.perform(patch("/admin/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"commissionPercent\":10.123}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.commissionPercent").isString());
    }

    @Test
    void rejectsEmptyOptionalCarAddress() throws Exception {
        mvc.perform(patch("/partner/cars/22e9ba33-1487-45b0-ae82-ddc69eb5774d")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"address\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.address").isString());
    }

    @Test
    void rejectsTooManyCarPhotos() throws Exception {
        String photos = "[" + "\"https://example.org/photo.jpg\",".repeat(15) + "\"https://example.org/last.jpg\"]";
        mvc.perform(patch("/partner/cars/22e9ba33-1487-45b0-ae82-ddc69eb5774d")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"photos\":" + photos + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.photos").isString());
    }

    @Test
    void rejectsEmptyAdminQuestionOptionByIndex() throws Exception {
        mvc.perform(post("/admin/pdd/questions").contentType(MediaType.APPLICATION_JSON).content("""
                {"text":"Как действовать?","variants":["Остановиться"," "],"correctIndex":0}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['fields']['variants[1]']").isString());
    }

    @Test
    void rejectsTooFewGroupTripParticipants() throws Exception {
        mvc.perform(post("/group-trips").contentType(MediaType.APPLICATION_JSON).content("""
                {"route":"Минск — Брест","date":"2099-01-01","maxParticipants":1}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.maxParticipants").isString());
    }

    @Test
    void rejectsNumericBookingTime() throws Exception {
        mvc.perform(post("/bookings").contentType(MediaType.APPLICATION_JSON).content("""
                {"carId":"22e9ba33-1487-45b0-ae82-ddc69eb5774d",
                 "plannedStartAt":1808730000,"plannedEndAt":"2027-04-26T11:00:00Z"}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.plannedStartAt").isString());
    }

    @Test
    void reportsInvalidBookingQueryDateByName() throws Exception {
        mvc.perform(get("/bookings/availability")
                        .queryParam("carId", "22e9ba33-1487-45b0-ae82-ddc69eb5774d")
                        .queryParam("start", "2027-02-31T09:00:00Z")
                        .queryParam("end", "2027-04-26T11:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.start").isString());
    }

    @Test
    void acceptsIsoBookingDatesWithOffset() throws Exception {
        mvc.perform(post("/bookings").contentType(MediaType.APPLICATION_JSON).content("""
                {"carId":"22e9ba33-1487-45b0-ae82-ddc69eb5774d",
                 "plannedStartAt":"2027-04-26T10:00:00+03:00","plannedEndAt":"2027-04-26T11:00:00Z"}
                """))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsANumberEncodedAsText() throws Exception {
        mvc.perform(patch("/admin/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minRatingsCount\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.minRatingsCount").value("Введите целое число"));
    }

    @Test
    void namesAnUnrecognizedBodyField() throws Exception {
        mvc.perform(patch("/users/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Анна\",\"firstNmae\":\"Анна\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.firstNmae").value("Неизвестное поле"));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({GlobalExceptionHandler.class, JsonRequestConfiguration.class, AuthController.class, UserController.class,
            PartnerBankDetailsController.class, PddTestController.class, AdminSettingsController.class,
            PartnerCarController.class, AdminPddQuestionController.class, GroupTripController.class, BookingController.class})
    static class MvcConfiguration {

        @Bean AuthService authService() { return mock(AuthService.class); }
        @Bean UserService userService() { return mock(UserService.class); }
        @Bean PartnerBankDetailsService bankDetailsService() { return mock(PartnerBankDetailsService.class); }
        @Bean PddTestService pddTestService() { return mock(PddTestService.class); }
        @Bean AdminSettingsService adminSettingsService() { return mock(AdminSettingsService.class); }
        @Bean CarService carService() { return mock(CarService.class); }
        @Bean PartnerIncomeService incomeService() { return mock(PartnerIncomeService.class); }
        @Bean AdminPddQuestionService adminPddQuestionService() { return mock(AdminPddQuestionService.class); }
        @Bean GroupTripService groupTripService() { return mock(GroupTripService.class); }
        @Bean GroupTripChatService groupTripChatService() { return mock(GroupTripChatService.class); }
        @Bean BookingService bookingService() { return mock(BookingService.class); }
        @Bean AgreementService agreementService() { return mock(AgreementService.class); }
    }
}
