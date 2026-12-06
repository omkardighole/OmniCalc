package com.mintues.conv.minutes_converter.controller;

import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.PdfConversionService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints dedicated to PDF Document Studio operations and PDF thumbnail previews.
 */
@RestController
@RequestMapping("/api/pdf")
public class PdfController {

    private final PdfConversionService pdfService;

    public PdfController(PdfConversionService pdfService) {
        this.pdfService = pdfService;
    }

    @PostMapping("/operate")
    public FileConversionResponse operate(
            @RequestBody FileConversionRequest request,
            HttpSession session) {
        if (request == null) {
            throw new FileConversionException("PDF operation request is required.");
        }
        return pdfService.performStudioOperation(request, session.getId());
    }

    @GetMapping("/thumbnail/{fileId}")
    public ResponseEntity<byte[]> thumbnail(
            @PathVariable("fileId") String fileId,
            HttpSession session) {
        byte[] png = pdfService.renderFirstPageThumbnail(fileId, session.getId());
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(png);
    }
}
