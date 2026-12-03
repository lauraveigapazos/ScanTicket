package es.udc.tfg.scanticket.model.services;

import es.udc.tfg.scanticket.model.common.exceptions.InstanceNotFoundException;
import es.udc.tfg.scanticket.model.entities.*;
import es.udc.tfg.scanticket.model.services.exceptions.InvalidImageException;
import es.udc.tfg.scanticket.model.services.exceptions.ReceiptProcessingException;
import lombok.extern.slf4j.Slf4j;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@RunWith(SpringRunner.class)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Slf4j
public class ReceiptServiceTest {

    private ReceiptService receiptService;

    @MockBean
    private ReceiptDao receiptDao;

    @MockBean
    private OcrService ocrService;

    @MockBean
    private UserService userService;

    @MockBean
    private UserCategoryService userCategoryService;

    private User testUser;
    private Receipt testReceipt;

    @Before
    public void setUp(){

        receiptService = new ReceiptServiceImpl(receiptDao, ocrService, userService, userCategoryService);

        testUser = new User("testUser", "password", "Test", "User", "test@test.com");
        testUser.setId(1L);

        testReceipt = new Receipt();
        testReceipt.setId(1L);
        testReceipt.setUser(testUser);
        testReceipt.setStore("Test Store");
        testReceipt.setTotal(BigDecimal.valueOf(25.50));
        testReceipt.setDate(LocalDate.of(2025, 7, 15));
        testReceipt.setTime(LocalTime.of(14, 30, 0));
    }

    @Test
    public void testMapOcrDataToReceipt_Success(){

        Map<String, Object> ocrData = createMockOcrData();

        Receipt receipt = receiptService.mapOcrDataToReceipt(testUser, ocrData);

        assertNotNull(receipt);
        assertEquals("Froiz", receipt.getStore());
        assertEquals("A36036739", receipt.getStoreCif());
        assertEquals(LocalDate.parse("2025-10-31"), receipt.getDate());
        assertEquals(LocalTime.parse("14:11:00"), receipt.getTime());
        assertEquals(BigDecimal.valueOf(3.58), receipt.getTotal());
        assertEquals("Tarjeta", receipt.getPaymentMethod());
        assertEquals(testUser, receipt.getUser());
    }

    @Test
    public void testMapOcrDataToReceipt_WithNullFields(){

        Map<String, Object> ocrData = new HashMap<>();
        ocrData.put("store", "Test Store");
        ocrData.put("total", 10.0);
        ocrData.put("subtotal", null);
        ocrData.put("tax_amount", null);
        ocrData.put("date", null);
        ocrData.put("time", null);

        Receipt receipt = receiptService.mapOcrDataToReceipt(testUser, ocrData);

        assertNotNull(receipt);
        assertEquals("Test Store", receipt.getStore());
        assertEquals(BigDecimal.valueOf(10.0), receipt.getTotal());
        assertNull(receipt.getDate());
        assertNull(receipt.getTime());
        assertNull(receipt.getSubtotal());
    }

    @Test
    public void testMapOcrDataToReceipt_WithItems(){
        Map<String, Object> ocrData = createMockOcrData();

        Receipt receipt = receiptService.mapOcrDataToReceipt(testUser, ocrData);

        assertNotNull(receipt.getItems());
        assertEquals(1, receipt.getItems().size());

        ReceiptItem item = receipt.getItems().get(0);
        assertEquals("Pila Froiz", item.getName());
        assertEquals(0, item.getQuantity().compareTo(BigDecimal.valueOf(1)));
        assertEquals("ud", item.getUnit());
        assertEquals(0, item.getUnitPrice().compareTo(BigDecimal.valueOf(1.0)));
        assertEquals(0, item.getTotalPrice().compareTo(BigDecimal.valueOf(1.0)));
        assertEquals("drogueria", item.getCategory());
        assertEquals("21%", item.getTax());
    }

    @Test
    public void testMapOcrDataToReceipt_WithRememberedUserCategory() {

        Map<String, Object> ocrData = createMockOcrData();

        UserCategory userCategory = new UserCategory(testUser, "Pila Froiz", "Hogar");

        when(userCategoryService.findByUserIdAndProductName(1L, "Pila Froiz"))
                .thenReturn(userCategory);

        Receipt receipt = receiptService.mapOcrDataToReceipt(testUser, ocrData);

        assertNotNull(receipt);
        assertEquals(1, receipt.getItems().size());

        ReceiptItem item = receipt.getItems().get(0);

        assertEquals("Pila Froiz", item.getName());
        assertEquals("drogueria", item.getCategory());
        assertEquals("Hogar", item.getUserCategory());

        verify(userCategoryService, times(1))
                .findByUserIdAndProductName(1L, "Pila Froiz");
    }

    @Test
    public void testMapOcrDataToReceipt_WithoutRememberedUserCategory() {

        Map<String, Object> ocrData = createMockOcrData();

        when(userCategoryService.findByUserIdAndProductName(1L, "Pila Froiz"))
                .thenReturn(null);

        Receipt receipt = receiptService.mapOcrDataToReceipt(testUser, ocrData);

        assertNotNull(receipt);
        assertEquals(1, receipt.getItems().size());

        ReceiptItem item = receipt.getItems().get(0);

        assertEquals("Pila Froiz", item.getName());
        assertEquals("drogueria", item.getCategory());
        assertNull(item.getUserCategory());

        verify(userCategoryService, times(1)).findByUserIdAndProductName(1L, "Pila Froiz");
    }

    @Test(expected = InvalidImageException.class)
    public void testSaveUploadedFile_NullFilename() throws IOException, InvalidImageException {

        MultipartFile file = new MockMultipartFile(
                "image",
                null,
                "image/jpeg",
                "content".getBytes()
        );

        receiptService.saveUploadedFile(file, 1L);
    }

    @Test(expected = InvalidImageException.class)
    public void testSaveUploadedFile_InvalidExtension() throws IOException, InvalidImageException{

        MultipartFile file = new MockMultipartFile(
                "image",
                "malicious.exe",
                "image/jpeg",
                "content".getBytes()
        );

        receiptService.saveUploadedFile(file, 1L);
    }

    @Test
    public void testUploadReceipt_Success() throws InstanceNotFoundException, IOException, InterruptedException, InvalidImageException, ReceiptProcessingException {

        //mock dependencies
        when(userService.findUserById(1L)).thenReturn(testUser);
        when(ocrService.extractReceiptData(anyString(), anyBoolean(), anyBoolean())).thenReturn(createMockOcrData());
        when(receiptDao.save(any(Receipt.class))).thenReturn(testReceipt);

        byte[] content = "fake image".getBytes();
        MultipartFile file = new MockMultipartFile(
                "image",
                "receipt.jpg",
                "image/jpeg",
                content
        );

        //mock file saving
        ReceiptService spyService = spy(receiptService);
        doReturn("/fake/path/receipt_1_123456.jpg").when(spyService).saveUploadedFile(file, 1L);

        Receipt result = spyService.uploadReceipt(1L, file, false, false);

        assertNotNull(result);
        assertEquals("Test Store", result.getStore());
        verify(userService, times(1)).findUserById(1L);
        verify(ocrService, times(1)).extractReceiptData(anyString(), anyBoolean(), anyBoolean());
        verify(receiptDao, times(1)).save(any(Receipt.class));
    }

    @Test
    public void testUpdateReceipt_Success() throws InstanceNotFoundException {

        ReceiptItem item = new ReceiptItem();
        item.setId(1L);
        item.setName("Old Product");
        item.setQuantity(BigDecimal.ONE);
        item.setUnit("unit");
        item.setUnitPrice(BigDecimal.valueOf(2.00));
        item.setTotalPrice(BigDecimal.valueOf(2.00));
        item.setCategory("Old Category");
        item.setTax("21%");

        testReceipt.setItems(new ArrayList<>());
        testReceipt.getItems().add(item);

        when(receiptDao.findByIdAndUserId(1L, 1L))
                .thenReturn(Optional.of(testReceipt));

        ReceiptItem itemUpdate = new ReceiptItem();
        itemUpdate.setId(1L);
        itemUpdate.setName("Updated Product");
        itemUpdate.setQuantity(BigDecimal.valueOf(2));
        itemUpdate.setUnit("kg");
        itemUpdate.setUnitPrice(BigDecimal.valueOf(3.50));
        itemUpdate.setTotalPrice(BigDecimal.valueOf(7.00));
        itemUpdate.setCategory("Alimentación");
        itemUpdate.setUserCategory("Comida");
        itemUpdate.setTax("10%");

        receiptService.updateReceipt(1L, 1L, "Updated Store", "B12345678",
                LocalDate.of(2025, 8, 1), LocalTime.of(10, 30),
                "Updated Address", "600123456",
                BigDecimal.valueOf(20.00), BigDecimal.valueOf(2.00), BigDecimal.valueOf(22.00),
                "CARD", List.of(itemUpdate));

        //receipt
        assertEquals("Updated Store", testReceipt.getStore());
        assertEquals("B12345678", testReceipt.getStoreCif());
        assertEquals(LocalDate.of(2025, 8, 1), testReceipt.getDate());
        assertEquals(LocalTime.of(10, 30), testReceipt.getTime());
        assertEquals("Updated Address", testReceipt.getAddress());
        assertEquals("600123456", testReceipt.getPhoneNumber());
        assertEquals(BigDecimal.valueOf(20.00), testReceipt.getSubtotal());
        assertEquals(BigDecimal.valueOf(2.00), testReceipt.getTaxAmount());
        assertEquals(BigDecimal.valueOf(22.00), testReceipt.getTotal());
        assertEquals("CARD", testReceipt.getPaymentMethod());

        //items
        assertEquals("Updated Product", item.getName());
        assertEquals(BigDecimal.valueOf(2), item.getQuantity());
        assertEquals("kg", item.getUnit());
        assertEquals(BigDecimal.valueOf(3.50), item.getUnitPrice());
        assertEquals(BigDecimal.valueOf(7.00), item.getTotalPrice());
        assertEquals("Alimentación", item.getCategory());
        assertEquals("Comida", item.getUserCategory());
        assertEquals("10%", item.getTax());

        verify(receiptDao).save(testReceipt);
        verify(userCategoryService, times(1)).saveCategory(1L, "Updated Product", "Comida");
    }

    @Test
    public void testUpdateReceipt_DoesNotSaveUserCategory() throws InstanceNotFoundException{

        ReceiptItem item = new ReceiptItem();
        item.setId(1L);
        item.setName("Old Product");

        testReceipt.setItems(new ArrayList<>());
        testReceipt.getItems().add(item);

        when(receiptDao.findByIdAndUserId(1L, 1L))
                .thenReturn(Optional.of(testReceipt));

        ReceiptItem itemUpdate = new ReceiptItem();
        itemUpdate.setId(1L);
        itemUpdate.setName("Updated Product");
        itemUpdate.setQuantity(BigDecimal.ONE);
        itemUpdate.setUnit("unit");
        itemUpdate.setUnitPrice(BigDecimal.valueOf(2.50));
        itemUpdate.setTotalPrice(BigDecimal.valueOf(2.50));
        itemUpdate.setCategory("Alimentación");
        itemUpdate.setTax("21%");
        itemUpdate.setUserCategory(null);

        receiptService.updateReceipt(1L, 1L, "Updated Store", "B12345678",
                LocalDate.of(2025, 8, 1), LocalTime.of(10, 30),
                "Updated Address", "600123456",
                BigDecimal.valueOf(20.00), BigDecimal.valueOf(2.00), BigDecimal.valueOf(22.00),
                "CARD", List.of(itemUpdate));

        assertNull(item.getUserCategory());
        verify(userCategoryService, never()).saveCategory(anyLong(), anyString(), anyString());
    }

    @Test(expected = InstanceNotFoundException.class)
    public void testUpdateReceipt_ReceiptNotFound() throws InstanceNotFoundException {

        when(receiptDao.findByIdAndUserId(999L, 1L))
                .thenReturn(Optional.empty());

        receiptService.updateReceipt(1L, 999L, "Updated Store", "B12345678",
                LocalDate.of(2025, 8, 1), LocalTime.of(10, 30),
                "Updated Address", "600123456", BigDecimal.valueOf(20.00),
                BigDecimal.valueOf(2.00), BigDecimal.valueOf(22.00), "CARD", new ArrayList<>());
    }

    @Test(expected = InstanceNotFoundException.class)
    public void testUpdateReceipt_ItemNotFound() throws InstanceNotFoundException {

        testReceipt.setItems(new ArrayList<>());

        when(receiptDao.findByIdAndUserId(1L, 1L))
                .thenReturn(Optional.of(testReceipt));

        ReceiptItem itemUpdate = new ReceiptItem();
        itemUpdate.setId(999L);
        itemUpdate.setName("New Product");
        itemUpdate.setQuantity(BigDecimal.ONE);
        itemUpdate.setUnit("unit");
        itemUpdate.setUnitPrice(BigDecimal.valueOf(2.50));
        itemUpdate.setTotalPrice(BigDecimal.valueOf(2.50));
        itemUpdate.setCategory("Alimentación");
        itemUpdate.setTax("21%");

        receiptService.updateReceipt(1L, 1L, "Updated Store", "B12345678",
                LocalDate.of(2025, 8, 1), LocalTime.of(10, 30),
                "Updated Address", "600123456",
                BigDecimal.valueOf(20.00), BigDecimal.valueOf(2.00), BigDecimal.valueOf(22.00),
                "CARD", List.of(itemUpdate));
    }



    @Test
    public void testDeleteReceipt_Success() throws InstanceNotFoundException {

        when(receiptDao.findByIdAndUserId(1L, 1L)).thenReturn(Optional.of(testReceipt));

        receiptService.deleteReceipt(1L, 1L);

        verify(receiptDao, times(1)).findByIdAndUserId(1L, 1L);
        verify(receiptDao, times(1)).delete(testReceipt);
    }

    @Test(expected = InstanceNotFoundException.class)
    public void testFindReceipt_NotFound() throws InstanceNotFoundException {

        when(receiptDao.findByIdAndUserId(999L, 1L)).thenReturn(Optional.empty());

        receiptService.findReceipt(1L, 999L);
    }

    @Test(expected = InstanceNotFoundException.class)
    public void testDeleteReceipt_NotFound() throws InstanceNotFoundException {

        when(receiptDao.findByIdAndUserId(999L, 1L)).thenReturn(Optional.empty());

        receiptService.deleteReceipt(1L, 999L);
    }

    //helper method
    private Map<String, Object> createMockOcrData(){

        Map<String, Object> ocrData = new HashMap<>();
        ocrData.put("store", "Froiz");
        ocrData.put("store_cif", "A36036739");
        ocrData.put("date", "2025-10-31");
        ocrData.put("time", "14:11:00");
        ocrData.put("address", "Avda. De Oza, 16");
        ocrData.put("phone_number", "981173354");
        ocrData.put("subtotal", null);
        ocrData.put("tax_amount", null);
        ocrData.put("total", 3.58);
        ocrData.put("payment_method", "Tarjeta");
        ocrData.put("raw_text", "test raw text");

        //items
        List<Map<String, Object>> items = new ArrayList<>();
        Map<String, Object> item = new HashMap<>();
        item.put("name", "Pila Froiz");
        item.put("quantity", 1);
        item.put("unit", "ud");
        item.put("unit_price", 1.0);
        item.put("total_price", 1.0);
        item.put("category", "drogueria");
        item.put("tax", "21%");
        items.add(item);

        ocrData.put("items", items);

        return ocrData;
    }
}
