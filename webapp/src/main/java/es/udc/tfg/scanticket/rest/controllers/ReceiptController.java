package es.udc.tfg.scanticket.rest.controllers;

import es.udc.tfg.scanticket.model.common.exceptions.InstanceNotFoundException;
import es.udc.tfg.scanticket.model.entities.Receipt;
import es.udc.tfg.scanticket.model.entities.ReceiptItem;
import es.udc.tfg.scanticket.model.entities.User;
import es.udc.tfg.scanticket.model.services.ReceiptService;
import es.udc.tfg.scanticket.model.services.UserService;
import es.udc.tfg.scanticket.model.services.exceptions.InvalidImageException;
import es.udc.tfg.scanticket.model.services.exceptions.ReceiptProcessingException;
import es.udc.tfg.scanticket.rest.common.ErrorsDto;
import es.udc.tfg.scanticket.rest.dtos.ReceiptConversor;
import es.udc.tfg.scanticket.rest.dtos.ReceiptDto;
import es.udc.tfg.scanticket.rest.dtos.ReceiptItemConversor;
import es.udc.tfg.scanticket.rest.dtos.ReceiptItemDto;
import org.springframework.context.MessageSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/receipts")
public class ReceiptController {

    private static final String INVALID_IMAGE_EXCEPTION_CODE = "project.exceptions.InvalidImageException";
    private static final String RECEIPT_PROCESSING_EXCEPTION_CODE = "project.exceptions.ReceiptProcessingException";

    private final ReceiptService receiptService;
    private final UserService userService;
    private final MessageSource messageSource;

    public ReceiptController(ReceiptService receiptService, UserService userService, MessageSource messageSource){
        this.receiptService = receiptService;
        this.userService = userService;
        this.messageSource = messageSource;
    }

    @ExceptionHandler(InvalidImageException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorsDto handleInvalidImageException(InvalidImageException exception, Locale locale) {
        String errorMessage = messageSource.getMessage(INVALID_IMAGE_EXCEPTION_CODE,
                new Object[] { exception.getFilename() }, exception.getMessage(), locale);
        return new ErrorsDto(errorMessage);
    }

    @ExceptionHandler(ReceiptProcessingException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorsDto handleReceiptProcessingException(ReceiptProcessingException exception, Locale locale) {
        String errorMessage = messageSource.getMessage(RECEIPT_PROCESSING_EXCEPTION_CODE,
                new Object[] { exception.getMessage() }, exception.getMessage(), locale);
        return new ErrorsDto(errorMessage);
    }

    @PostMapping
    public ResponseEntity<ReceiptDto> uploadReceipt(@RequestAttribute Long userId, @RequestParam("image") MultipartFile imageFile,
            @RequestParam(defaultValue = "false") boolean rotated, @RequestParam(defaultValue = "false") boolean crumpled)
            throws InvalidImageException, ReceiptProcessingException, InstanceNotFoundException{

        User user = userService.loginFromId(userId);

        if (imageFile.isEmpty()){
            throw new InvalidImageException("El archivo está vacío", imageFile.getOriginalFilename());
        }

        String contentType = imageFile.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new InvalidImageException("El archivo debe ser una imagen válida", imageFile.getOriginalFilename());
        }

        Receipt receipt = receiptService.uploadReceipt(userId, imageFile, rotated, crumpled);
        ReceiptDto receiptDto = ReceiptConversor.toReceiptDto(receipt);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(receipt.getId())
                .toUri();

        return ResponseEntity.created(location).body(receiptDto);
    }

    @GetMapping("/{receiptId}")
    public ResponseEntity<ReceiptDto> getReceipt(@RequestAttribute Long userId, @PathVariable Long receiptId)
            throws InstanceNotFoundException {

        Receipt receipt = receiptService.findReceipt(userId, receiptId);
        return ResponseEntity.ok(ReceiptConversor.toReceiptDto(receipt));
    }
    @GetMapping
    public ResponseEntity<List<ReceiptDto>> getUserReceipts(@RequestAttribute Long userId){

        List<Receipt> receipts = receiptService.findReceiptsByUser(userId);
        List<ReceiptDto> receiptDtos = ReceiptConversor.toReceiptDtos(receipts);
        return ResponseEntity.ok(receiptDtos);
    }

    @GetMapping("/{receiptId}/image")
    public ResponseEntity<Resource> getReceiptImage(@RequestAttribute Long userId, @PathVariable Long receiptId) throws InstanceNotFoundException, IOException {

        System.out.println("getReceiptImage called - userId: " + userId + ", receiptId: " + receiptId);

        Receipt receipt = receiptService.findReceipt(userId, receiptId);

        System.out.println("Receipt found: " + receipt);
        System.out.println("Image path: " + (receipt != null ? receipt.getImagePath() : "null"));

        if (receipt == null || receipt.getImagePath() == null) {
            return ResponseEntity.notFound().build();
        }

        File file = new File(receipt.getImagePath());
        System.out.println("File exists: " + file.exists() + " at path: " + file.getAbsolutePath());

        if (!file.exists()) {
            return ResponseEntity.notFound().build();
        }

        Resource resource = new FileSystemResource(file);
        String contentType = Files.probeContentType(file.toPath());

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType != null ? contentType : "image/jpeg"))
                .body(resource);
    }

    @PutMapping("/{receiptId}")
    public ResponseEntity<ReceiptDto> updateReceipt(@RequestAttribute Long userId, @PathVariable Long receiptId, @Validated @RequestBody ReceiptDto receiptDto)
            throws InstanceNotFoundException{

        List<ReceiptItem> items = null;

        if (receiptDto.getItems() != null){
            items = ReceiptItemConversor.toReceiptItems(receiptDto.getItems());
        }

        receiptService.updateReceipt(userId, receiptId, receiptDto.getStore(),
                receiptDto.getStoreCif(), receiptDto.getDate(), receiptDto.getTime(),
                receiptDto.getAddress(), receiptDto.getPhoneNumber(), receiptDto.getSubtotal(),
                receiptDto.getTaxAmount(), receiptDto.getTotal(), receiptDto.getPaymentMethod(), items);

        Receipt receipt = receiptService.findReceipt(userId, receiptId);

        return ResponseEntity.ok(ReceiptConversor.toReceiptDto(receipt));
    }

    @DeleteMapping("/{receiptId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReceipt(@RequestAttribute Long userId, @PathVariable Long receiptId) throws InstanceNotFoundException{
        receiptService.deleteReceipt(userId, receiptId);
    }
}
