package com.xmlxsd.validator.controller;

import com.xmlxsd.validator.service.XmlValidationService;
import com.xmlxsd.validator.service.XmlValidationService.ValidationResult;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.*;

import java.io.IOException;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ValidationController {

    private final XmlValidationService service;

    public ValidationController(XmlValidationService service) {
        this.service = service;
    }

    /** Forma 1 (recomendada): enviar XML + lista de XSDs (multipart) */
    @PostMapping(
            value = "/validate",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<?> validate(
            @RequestPart("xml") MultipartFile xml,
            @RequestPart(value = "xsds", required = false) List<MultipartFile> xsds
    ) throws IOException {

        byte[] xmlBytes = xml.getBytes();
        List<byte[]> xsdBytes = new ArrayList<>();
        if (xsds != null) {
            for (MultipartFile x : xsds) xsdBytes.add(x.getBytes());
        }

        ValidationResult r = (xsdBytes.isEmpty())
                ? service.validateWithDefaultXsd(xmlBytes) // fallback para o XSD padrão do classpath
                : service.validate(xmlBytes, xsdBytes);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("valid", r.valid);
        body.put("errors", r.errors);
        body.put("raw", r.rawReport);
        return ResponseEntity.ok(body);
    }

    /** Conveniência: valida um XML bruto (text/xml) usando o XSD padrão do classpath. */
    @PostMapping(
            value = "/validate-default",
            consumes = { MediaType.TEXT_XML_VALUE, MediaType.APPLICATION_XML_VALUE },
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<?> validateDefault(@RequestBody byte[] xmlBytes) {
        ValidationResult r = service.validateWithDefaultXsd(xmlBytes);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("valid", r.valid);
        body.put("errors", r.errors);
        body.put("raw", r.rawReport);
        return ResponseEntity.ok(body);
    }
}
