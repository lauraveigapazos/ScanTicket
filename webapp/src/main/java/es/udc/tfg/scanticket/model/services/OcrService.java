package es.udc.tfg.scanticket.model.services;

import java.io.IOException;
import java.util.Map;

public interface OcrService {

    /**
     * @param rotated  enable whole-page orientation detection
     * @param crumpled enable document unwarping
     */
    Map<String, Object> extractReceiptData(String imagePath, boolean rotated, boolean crumpled)
            throws IOException, InterruptedException;

    String readProcessOutput(Process process) throws IOException;

    Map<String, Object> parseOcrOutput(String output);

    String extractJsonFromOutput(String output);
}
