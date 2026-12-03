package es.udc.tfg.scanticket.rest;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import es.udc.tfg.scanticket.model.entities.Receipt;
import es.udc.tfg.scanticket.model.entities.ReceiptItem;
import es.udc.tfg.scanticket.model.entities.User;
import es.udc.tfg.scanticket.rest.dtos.AuthenticatedUserDto;
import es.udc.tfg.scanticket.rest.dtos.ReceiptConversor;
import es.udc.tfg.scanticket.rest.dtos.ReceiptDto;
import es.udc.tfg.scanticket.rest.dtos.ReceiptItemConversor;
import es.udc.tfg.scanticket.rest.dtos.ReceiptItemDto;
import es.udc.tfg.scanticket.rest.dtos.StatisticsConversor;
import es.udc.tfg.scanticket.rest.dtos.StatisticsDto;
import es.udc.tfg.scanticket.rest.dtos.UserConversor;
import es.udc.tfg.scanticket.rest.dtos.UserDto;

/**
 * Unit tests for the entity/DTO conversion classes. No Spring context needed.
 */
public class ConversorTest {

    private User user() {
        User user = new User("user", "secret", "First", "Last", "user@test.com");
        user.setId(7L);
        user.setRole(User.RoleType.USER);
        user.setProfilePicture(new byte[] { 9 });
        return user;
    }

    private Receipt receipt() {

        Receipt receipt = new Receipt(user(), new BigDecimal("3.58"));
        receipt.setId(1L);
        receipt.setStore("Froiz");
        receipt.setStoreCif("A36036739");
        receipt.setDate(LocalDate.of(2025, 10, 31));
        receipt.setTime(LocalTime.of(14, 11));
        receipt.setAddress("Avda. de Oza, 16");
        receipt.setPhoneNumber("981173354");
        receipt.setSubtotal(new BigDecimal("2.96"));
        receipt.setTaxAmount(new BigDecimal("0.62"));
        receipt.setPaymentMethod("Tarjeta");
        receipt.setImagePath("/tmp/ticket.jpg");

        return receipt;

    }

    private ReceiptItem item(Receipt receipt) {

        ReceiptItem item = new ReceiptItem();
        item.setId(2L);
        item.setReceipt(receipt);
        item.setName("Pila");
        item.setQuantity(BigDecimal.ONE);
        item.setUnit("ud");
        item.setUnitPrice(new BigDecimal("3.58"));
        item.setTotalPrice(new BigDecimal("3.58"));
        item.setCategory("HOUSEHOLD_CLEANING");
        item.setUserCategory("Casa");
        item.setTax("21%");

        return item;

    }

    @Test
    public void testUserToDto() {

        UserDto dto = UserConversor.toUserDto(user());

        assertEquals(Long.valueOf(7L), dto.getId());
        assertEquals("user", dto.getUserName());
        assertEquals("First", dto.getFirstName());
        assertEquals("Last", dto.getLastName());
        assertEquals("user@test.com", dto.getEmail());
        assertEquals("USER", dto.getRole());
        assertArrayEquals(new byte[] { 9 }, dto.getProfilePicture());
        assertNull("password must never reach the client", dto.getPassword());

    }

    @Test
    public void testDtoToUser() {

        UserDto dto = new UserDto(null, "user", "First", "Last", "user@test.com", new byte[] { 9 }, null);
        dto.setPassword("secret");

        User user = UserConversor.toUser(dto);

        assertEquals("user", user.getUserName());
        assertEquals("secret", user.getPassword());
        assertEquals("user@test.com", user.getEmail());
        assertArrayEquals(new byte[] { 9 }, user.getProfilePicture());

    }

    @Test
    public void testUserDtoTrimsAndAcceptsNull() {

        UserDto dto = new UserDto(null, " user ", " First ", " Last ", " user@test.com ", null, null);

        assertEquals("user", dto.getUserName());
        assertEquals("First", dto.getFirstName());
        assertEquals("Last", dto.getLastName());
        assertEquals("user@test.com", dto.getEmail());

        dto.setUserName(null);
        dto.setFirstName(null);
        dto.setLastName(null);
        dto.setEmail(null);

        assertNull(dto.getUserName());
        assertNull(dto.getFirstName());
        assertNull(dto.getLastName());
        assertNull(dto.getEmail());

    }

    @Test
    public void testToAuthenticatedUserDto() {

        AuthenticatedUserDto dto = UserConversor.toAuthenticatedUserDto("token", user());

        assertEquals("token", dto.getServiceToken());
        assertEquals("user", dto.getUserDto().getUserName());

    }

    @Test
    public void testReceiptToDto() {

        Receipt receipt = receipt();
        receipt.setItems(List.of(item(receipt)));

        ReceiptDto dto = ReceiptConversor.toReceiptDto(receipt);

        assertEquals(Long.valueOf(1L), dto.getId());
        assertEquals(Long.valueOf(7L), dto.getUserId());
        assertEquals("Froiz", dto.getStore());
        assertEquals("A36036739", dto.getStoreCif());
        assertEquals(LocalDate.of(2025, 10, 31), dto.getDate());
        assertEquals(LocalTime.of(14, 11), dto.getTime());
        assertEquals("Avda. de Oza, 16", dto.getAddress());
        assertEquals("981173354", dto.getPhoneNumber());
        assertEquals(new BigDecimal("2.96"), dto.getSubtotal());
        assertEquals(new BigDecimal("0.62"), dto.getTaxAmount());
        assertEquals(new BigDecimal("3.58"), dto.getTotal());
        assertEquals("Tarjeta", dto.getPaymentMethod());
        assertEquals("/tmp/ticket.jpg", dto.getImagePath());
        assertEquals(1, dto.getItems().size());
        assertEquals(Long.valueOf(1L), dto.getItems().get(0).getReceiptId());

    }

    @Test
    public void testReceiptWithoutItemsToDto() {

        Receipt receipt = receipt();
        receipt.setItems(null);

        assertTrue(ReceiptConversor.toReceiptDto(receipt).getItems().isEmpty());

    }

    @Test
    public void testReceiptListToDtos() {

        Receipt receipt = receipt();
        receipt.setItems(List.of());

        assertEquals(2, ReceiptConversor.toReceiptDtos(List.of(receipt, receipt)).size());

    }

    @Test
    public void testReceiptItemRoundTrip() {

        ReceiptItemDto dto = ReceiptItemConversor.toReceiptItemDto(item(receipt()));
        ReceiptItem back = ReceiptItemConversor.toReceiptItems(List.of(dto)).get(0);

        assertEquals(Long.valueOf(2L), back.getId());
        assertEquals("Pila", back.getName());
        assertEquals(BigDecimal.ONE, back.getQuantity());
        assertEquals("ud", back.getUnit());
        assertEquals(new BigDecimal("3.58"), back.getUnitPrice());
        assertEquals(new BigDecimal("3.58"), back.getTotalPrice());
        assertEquals("HOUSEHOLD_CLEANING", back.getCategory());
        assertEquals("Casa", back.getUserCategory());
        assertEquals("21%", back.getTax());
        assertNull("receipt is resolved by the service, not by the DTO", back.getReceipt());

    }

    @Test
    public void testStatisticsToDto() {

        Map<LocalDate, BigDecimal> daily = new LinkedHashMap<>();
        daily.put(LocalDate.of(2025, 10, 3), new BigDecimal("5.00"));
        daily.put(LocalDate.of(2025, 10, 15), new BigDecimal("7.50"));

        Map<String, Object> stats = new HashMap<>();
        stats.put("period", YearMonth.of(2025, 10));
        stats.put("totalSpent", new BigDecimal("12.50"));
        stats.put("receiptCount", 2);
        stats.put("averageSpendingPerDay", new BigDecimal("0.40"));
        stats.put("dailySpending", daily);
        stats.put("spendingByCategory", Map.of("DAIRY_EGGS", new BigDecimal("12.50")));
        stats.put("spendingByAutomaticCategory", Map.of());
        stats.put("spendingByUserCategory", null);

        StatisticsDto dto = StatisticsConversor.toStatisticsDto(stats);

        assertEquals(YearMonth.of(2025, 10), dto.getPeriod());
        assertEquals(new BigDecimal("12.50"), dto.getTotalSpent());
        assertEquals(2, dto.getReceiptCount());
        assertEquals(new BigDecimal("0.40"), dto.getAverageSpendingPerDay());
        assertEquals(2, dto.getDailySpending().size());
        assertEquals(3, dto.getDailySpending().get(0).getDay());
        assertEquals(new BigDecimal("7.50"), dto.getDailySpending().get(1).getAmount());
        assertEquals("DAIRY_EGGS", dto.getSpendingByCategory().get(0).getCategory());
        assertTrue(dto.getSpendingByAutomaticCategory().isEmpty());
        assertTrue(dto.getSpendingByUserCategory().isEmpty());

        assertEquals(1, StatisticsConversor.toStatisticDtos(List.of(stats)).size());

    }

}
