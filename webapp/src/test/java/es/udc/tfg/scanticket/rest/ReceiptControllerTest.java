package es.udc.tfg.scanticket.rest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import es.udc.tfg.scanticket.model.entities.Receipt;
import es.udc.tfg.scanticket.model.entities.ReceiptDao;
import es.udc.tfg.scanticket.model.entities.ReceiptItem;
import es.udc.tfg.scanticket.model.entities.User;
import es.udc.tfg.scanticket.model.entities.User.RoleType;
import es.udc.tfg.scanticket.model.entities.UserDao;
import es.udc.tfg.scanticket.model.services.EmailService;
import es.udc.tfg.scanticket.model.services.OcrService;
import es.udc.tfg.scanticket.rest.common.JwtGenerator;
import es.udc.tfg.scanticket.rest.common.JwtInfo;
import es.udc.tfg.scanticket.rest.dtos.ReceiptConversor;
import es.udc.tfg.scanticket.rest.dtos.ReceiptDto;

/**
 * MockMvc tests for every ReceiptController endpoint. OCR is mocked; the database is H2.
 */
@RunWith(SpringRunner.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class ReceiptControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private UserDao userDao;

    @Autowired
    private ReceiptDao receiptDao;

    @Autowired
    private JwtGenerator jwtGenerator;

    @MockBean
    private OcrService ocrService;

    @MockBean
    private EmailService emailService;

    private User user;
    private String auth;

    @Before
    public void setUp() {
        user = createUser("receiptUser");
        auth = bearer(user);
    }

    private User createUser(String userName) {
        User newUser = new User(userName, "password", "First", "Last", userName + "@test.com");
        newUser.setRole(RoleType.USER);
        return userDao.save(newUser);
    }

    private String bearer(User owner) {
        return "Bearer " + jwtGenerator.generate(new JwtInfo(owner.getId(), owner.getUserName(), owner.getRole().toString()));
    }

    private Receipt createReceipt(User owner) {

        Receipt receipt = new Receipt(owner, new BigDecimal("12.50"));
        receipt.setStore("Froiz");
        receipt.setDate(LocalDate.of(2025, 10, 31));

        ReceiptItem item = new ReceiptItem();
        item.setReceipt(receipt);
        item.setName("Leche");
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal("12.50"));
        item.setTotalPrice(new BigDecimal("12.50"));
        item.setCategory("DAIRY_EGGS");

        List<ReceiptItem> items = new ArrayList<>();
        items.add(item);
        receipt.setItems(items);

        return receiptDao.save(receipt);

    }

    private MockMultipartFile image(String filename, String contentType) {
        return new MockMultipartFile("image", filename, contentType, new byte[] { 1, 2, 3 });
    }

    @Test
    public void testUploadReceipt_Created() throws Exception {

        Map<String, Object> ocrData = new HashMap<>();
        ocrData.put("store", "Froiz");
        ocrData.put("total", 3.58);
        when(ocrService.extractReceiptData(anyString(), anyBoolean(), anyBoolean())).thenReturn(ocrData);

        mockMvc.perform(multipart("/api/receipts").file(image("ticket.jpg", "image/jpeg")).header("Authorization", auth))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.store").value("Froiz"))
                .andExpect(jsonPath("$.userId").value(user.getId()));

    }

    @Test
    public void testUploadReceipt_DefaultsToNoOcrOptions() throws Exception {

        when(ocrService.extractReceiptData(anyString(), anyBoolean(), anyBoolean())).thenReturn(Map.of("total", 1.0));

        mockMvc.perform(multipart("/api/receipts").file(image("ticket.jpg", "image/jpeg")).header("Authorization", auth))
                .andExpect(status().isCreated());

        verify(ocrService).extractReceiptData(anyString(), eq(false), eq(false));

    }

    @Test
    public void testUploadReceipt_PassesOcrOptions() throws Exception {

        when(ocrService.extractReceiptData(anyString(), anyBoolean(), anyBoolean())).thenReturn(Map.of("total", 1.0));

        mockMvc.perform(multipart("/api/receipts").file(image("ticket.jpg", "image/jpeg"))
                .param("rotated", "true").param("crumpled", "true").header("Authorization", auth))
                .andExpect(status().isCreated());

        verify(ocrService).extractReceiptData(anyString(), eq(true), eq(true));

    }

    @Test
    public void testUploadReceipt_InvalidOcrOption() throws Exception {

        mockMvc.perform(multipart("/api/receipts").file(image("ticket.jpg", "image/jpeg"))
                .param("rotated", "maybe").header("Authorization", auth))
                .andExpect(status().isBadRequest());

        verify(ocrService, never()).extractReceiptData(anyString(), anyBoolean(), anyBoolean());

    }

    @Test
    public void testUploadReceipt_EmptyFile() throws Exception {

        mockMvc.perform(multipart("/api/receipts")
                .file(new MockMultipartFile("image", "ticket.jpg", "image/jpeg", new byte[0]))
                .header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.globalError").isNotEmpty());

        verify(ocrService, never()).extractReceiptData(anyString(), anyBoolean(), anyBoolean());

    }

    @Test
    public void testUploadReceipt_NotAnImage() throws Exception {

        mockMvc.perform(multipart("/api/receipts").file(image("notes.txt", "text/plain")).header("Authorization", auth))
                .andExpect(status().isBadRequest());

    }

    @Test
    public void testUploadReceipt_InvalidExtension() throws Exception {

        mockMvc.perform(multipart("/api/receipts").file(image("ticket.svg", "image/svg+xml")).header("Authorization", auth))
                .andExpect(status().isBadRequest());

    }

    @Test
    public void testUploadReceipt_OcrFailure() throws Exception {

        when(ocrService.extractReceiptData(anyString(), anyBoolean(), anyBoolean())).thenThrow(new RuntimeException("worker died"));

        mockMvc.perform(multipart("/api/receipts").file(image("ticket.jpg", "image/jpeg")).header("Authorization", auth))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.globalError").isNotEmpty());

    }

    @Test
    public void testUploadReceipt_Unauthenticated() throws Exception {

        mockMvc.perform(multipart("/api/receipts").file(image("ticket.jpg", "image/jpeg")))
                .andExpect(status().isForbidden());

    }

    @Test
    public void testGetReceipt_Ok() throws Exception {

        Receipt receipt = createReceipt(user);

        mockMvc.perform(get("/api/receipts/" + receipt.getId()).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(receipt.getId()))
                .andExpect(jsonPath("$.store").value("Froiz"))
                .andExpect(jsonPath("$.items[0].name").value("Leche"));

    }

    @Test
    public void testGetReceipt_OtherUsersReceipt() throws Exception {

        Receipt receipt = createReceipt(createUser("other"));

        mockMvc.perform(get("/api/receipts/" + receipt.getId()).header("Authorization", auth))
                .andExpect(status().isNotFound());

    }

    @Test
    public void testGetUserReceipts_OnlyOwnReceipts() throws Exception {

        createReceipt(user);
        createReceipt(user);
        createReceipt(createUser("other"));

        mockMvc.perform(get("/api/receipts").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

    }

    @Test
    public void testGetReceiptImage_Ok() throws Exception {

        Path dir = Files.createDirectories(Paths.get("target", "test-uploads", "controller"));
        Path file = Files.write(dir.resolve("ticket.png"), new byte[] { 1, 2, 3 });
        Receipt receipt = createReceipt(user);
        receipt.setImagePath(file.toAbsolutePath().toString());

        mockMvc.perform(get("/api/receipts/" + receipt.getId() + "/image").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(content().bytes(new byte[] { 1, 2, 3 }));

    }

    @Test
    public void testGetReceiptImage_NoImagePath() throws Exception {

        Receipt receipt = createReceipt(user);

        mockMvc.perform(get("/api/receipts/" + receipt.getId() + "/image").header("Authorization", auth))
                .andExpect(status().isNotFound());

    }

    @Test
    public void testGetReceiptImage_FileMissing() throws Exception {

        Receipt receipt = createReceipt(user);
        receipt.setImagePath(Paths.get("target", "test-uploads", "missing.png").toAbsolutePath().toString());

        mockMvc.perform(get("/api/receipts/" + receipt.getId() + "/image").header("Authorization", auth))
                .andExpect(status().isNotFound());

    }

    @Test
    public void testUpdateReceipt_Ok() throws Exception {

        Receipt receipt = createReceipt(user);
        ReceiptDto dto = ReceiptConversor.toReceiptDto(receipt);
        dto.setStore("Gadis");
        dto.setTotal(new BigDecimal("20.00"));
        dto.getItems().get(0).setUserCategory("Desayuno");

        mockMvc.perform(put("/api/receipts/" + receipt.getId()).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.store").value("Gadis"))
                .andExpect(jsonPath("$.total").value(20.00))
                .andExpect(jsonPath("$.items[0].userCategory").value("Desayuno"));

    }

    @Test
    public void testUpdateReceipt_UnknownItem() throws Exception {

        Receipt receipt = createReceipt(user);
        ReceiptDto dto = ReceiptConversor.toReceiptDto(receipt);
        dto.getItems().get(0).setId(-1L);

        mockMvc.perform(put("/api/receipts/" + receipt.getId()).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(dto)))
                .andExpect(status().isNotFound());

    }

    @Test
    public void testUpdateReceipt_OtherUsersReceipt() throws Exception {

        Receipt receipt = createReceipt(createUser("other"));
        ReceiptDto dto = ReceiptConversor.toReceiptDto(receipt);
        dto.setItems(null);

        mockMvc.perform(put("/api/receipts/" + receipt.getId()).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(dto)))
                .andExpect(status().isNotFound());

        assertEquals("Froiz", receiptDao.findById(receipt.getId()).get().getStore());

    }

    @Test
    public void testUpdateReceipt_InvalidCategory() throws Exception {

        Receipt receipt = createReceipt(user);
        ReceiptDto dto = ReceiptConversor.toReceiptDto(receipt);
        dto.getItems().get(0).setCategory("NOT_A_CATEGORY");

        mockMvc.perform(put("/api/receipts/" + receipt.getId()).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(dto)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());

    }

    @Test
    public void testGetReceipt_NonExistent() throws Exception {

        mockMvc.perform(get("/api/receipts/-1").header("Authorization", auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.globalError").isNotEmpty());

    }

    @Test
    public void testGetReceiptImage_OtherUsersReceipt() throws Exception {

        Receipt receipt = createReceipt(createUser("other"));

        mockMvc.perform(get("/api/receipts/" + receipt.getId() + "/image").header("Authorization", auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.globalError").isNotEmpty());

    }

    @Test
    public void testDeleteReceipt_NonExistent() throws Exception {

        mockMvc.perform(delete("/api/receipts/-1").header("Authorization", auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.globalError").isNotEmpty());

    }

    @Test
    public void testDeleteReceipt_OtherUsersReceipt() throws Exception {

        Receipt receipt = createReceipt(createUser("other"));

        mockMvc.perform(delete("/api/receipts/" + receipt.getId()).header("Authorization", auth))
                .andExpect(status().isNotFound());

        assertTrue(receiptDao.findById(receipt.getId()).isPresent());

    }

    @Test
    public void testDeleteReceipt_NoContent() throws Exception {

        Receipt receipt = createReceipt(user);

        mockMvc.perform(delete("/api/receipts/" + receipt.getId()).header("Authorization", auth))
                .andExpect(status().isNoContent());

        assertFalse(receiptDao.findById(receipt.getId()).isPresent());

    }

}
