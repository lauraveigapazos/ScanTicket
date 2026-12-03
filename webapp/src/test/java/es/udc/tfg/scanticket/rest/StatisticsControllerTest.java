package es.udc.tfg.scanticket.rest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import es.udc.tfg.scanticket.model.entities.Receipt;
import es.udc.tfg.scanticket.model.entities.ReceiptDao;
import es.udc.tfg.scanticket.model.entities.ReceiptItem;
import es.udc.tfg.scanticket.model.entities.User;
import es.udc.tfg.scanticket.model.entities.User.RoleType;
import es.udc.tfg.scanticket.model.entities.UserDao;
import es.udc.tfg.scanticket.model.services.EmailService;
import es.udc.tfg.scanticket.rest.common.JwtGenerator;
import es.udc.tfg.scanticket.rest.common.JwtInfo;

/**
 * MockMvc tests for StatisticsController.
 */
@RunWith(SpringRunner.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class StatisticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserDao userDao;

    @Autowired
    private ReceiptDao receiptDao;

    @Autowired
    private JwtGenerator jwtGenerator;

    @MockBean
    private EmailService emailService;

    private User user;
    private String auth;

    @Before
    public void setUp() {

        user = new User("statsUser", "password", "First", "Last", "stats@test.com");
        user.setRole(RoleType.USER);
        user = userDao.save(user);
        auth = "Bearer " + jwtGenerator.generate(new JwtInfo(user.getId(), user.getUserName(), "USER"));

        Receipt receipt = new Receipt(user, new BigDecimal("10.00"));
        receipt.setDate(LocalDate.of(2025, 10, 15));

        ReceiptItem item = new ReceiptItem();
        item.setReceipt(receipt);
        item.setName("Leche");
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal("10.00"));
        item.setTotalPrice(new BigDecimal("10.00"));
        item.setCategory("DAIRY_EGGS");

        List<ReceiptItem> items = new ArrayList<>();
        items.add(item);
        receipt.setItems(items);
        receiptDao.save(receipt);

    }

    @Test
    public void testGetStatistics_DateRange() throws Exception {

        mockMvc.perform(get("/api/statistics").param("startDate", "2025-10-01").param("endDate", "2025-10-31")
                .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receiptCount").value(1))
                .andExpect(jsonPath("$.totalSpent").value(10.00))
                .andExpect(jsonPath("$.spendingByCategory[0].category").value("DAIRY_EGGS"))
                .andExpect(jsonPath("$.dailySpending").isArray());

    }

    @Test
    public void testGetStatistics_EmptyRange() throws Exception {

        mockMvc.perform(get("/api/statistics").param("startDate", "2024-01-01").param("endDate", "2024-01-31")
                .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receiptCount").value(0))
                .andExpect(jsonPath("$.spendingByCategory.length()").value(0));

    }

    @Test
    public void testGetStatistics_DefaultPeriod() throws Exception {

        mockMvc.perform(get("/api/statistics").header("Authorization", auth))
                .andExpect(status().isOk());

    }

    @Test
    public void testGetStatistics_InvalidDate() throws Exception {

        mockMvc.perform(get("/api/statistics").param("startDate", "31/10/2025").header("Authorization", auth))
                .andExpect(status().isBadRequest());

    }

    @Test
    public void testGetStatistics_Unauthenticated() throws Exception {

        mockMvc.perform(get("/api/statistics"))
                .andExpect(status().isForbidden());

    }

}
