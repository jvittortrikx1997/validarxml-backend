package com.xmlxsd.validator.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.w3c.dom.ls.LSInput;
import org.w3c.dom.ls.LSResourceResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.XMLConstants;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.*;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class XmlValidationService {

    public static class ValidationResult {
        public boolean valid;
        public List<String> errors = new ArrayList<>();
        public String rawReport;
    }

    /** Valida um XML contra uma lista de XSDs (bytes). */
    public ValidationResult validate(byte[] xmlBytes, List<byte[]> xsds) {
        ValidationResult vr = new ValidationResult();
        final List<String> msgs = new ArrayList<>();

        try {
            Schema schema = buildSchema(xsds); // <- agora com ResourceResolver de classpath
            Validator validator = schema.newValidator();
            validator.setErrorHandler(new ErrorHandler() {
                @Override public void warning(SAXParseException e)   { msgs.add(formatMsg("WARN", e)); }
                @Override public void error(SAXParseException e)     { msgs.add(formatMsg("ERROR", e)); }
                @Override public void fatalError(SAXParseException e){ msgs.add(formatMsg("FATAL", e)); }
            });

            try {
                validator.validate(new StreamSource(new ByteArrayInputStream(xmlBytes)));
            } catch (SAXException | IOException e) {
                msgs.add("EXCEPTION: " + e.getMessage());
            }

            vr.valid = msgs.isEmpty();
            if (!vr.valid) vr.errors.addAll(msgs);
            vr.rawReport = "validated:" + vr.valid + " errors:" + msgs.size();
            return vr;

        } catch (SAXException e) {
            vr.valid = false;
            vr.errors.add("Erro ao carregar/compilar XSD(s): " + e.getMessage());
            return vr;
        }
    }

    /** Fallback: se xsds == null/empty, usa o XSD padrão no classpath (NFSe_v1.00.xsd). */
    public ValidationResult validateWithDefaultXsd(byte[] xmlBytes) {
        try {
            byte[] xsd = readClasspathBytes("xsd/NFSe_v1.00.xsd");
            List<byte[]> xsds = new ArrayList<>();
            if (xsd != null) xsds.add(xsd);
            if (xsds.isEmpty()) {
                ValidationResult vr = new ValidationResult();
                vr.valid = false;
                vr.errors.add("XSD padrão não encontrado no classpath: xsd/NFSe_v1.00.xsd");
                return vr;
            }
            return validate(xmlBytes, xsds);
        } catch (IOException e) {
            ValidationResult vr = new ValidationResult();
            vr.valid = false;
            vr.errors.add("Falha ao ler XSD do classpath: " + e.getMessage());
            return vr;
        }
    }

    private Schema buildSchema(List<byte[]> xsds) throws SAXException {
        SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);

        // Bloqueia acessos externos diretos (segurança)
        try {
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        } catch (Exception ignored) {}

        // Resolver que busca imports/includes do classpath em "xsd/"
        factory.setResourceResolver(new ClasspathXsdResolver("xsd/"));

        Source[] arr = xsds.stream()
                .filter(Objects::nonNull)
                .map(b -> new StreamSource(new ByteArrayInputStream(b)))
                .toArray(Source[]::new);
        return factory.newSchema(arr);
    }

    private byte[] readClasspathBytes(String path) throws IOException {
        ClassPathResource cpr = new ClassPathResource(path);
        if (!cpr.exists()) return null;
        try (InputStream in = cpr.getInputStream();
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            in.transferTo(baos);
            return baos.toByteArray();
        }
    }

    private static String formatMsg(String level, SAXParseException e) {
        int line = e.getLineNumber();
        int col = e.getColumnNumber();
        String sysId = e.getSystemId();
        String where = (line > 0 ? "line " + line : "") + (col > 0 ? ", col " + col : "");
        if (!where.isEmpty()) where = "[" + where.replaceFirst(Pattern.quote(", "), ", ") + "] ";
        return String.format("%s%s%s: %s",
                (sysId != null ? sysId + " " : ""),
                where,
                level,
                e.getMessage());
    }

    /** LSResourceResolver que resolve href/systemId a partir de /xsd no classpath */
    static class ClasspathXsdResolver implements LSResourceResolver {
        private final String base;

        ClasspathXsdResolver(String baseFolder) {
            String b = (baseFolder == null ? "" : baseFolder.trim());
            this.base = b.endsWith("/") ? b : b + "/";
        }

        @Override
        public LSInput resolveResource(String type, String namespaceURI, String publicId, String systemId, String baseURI) {
            // Escolhe o nome do arquivo vindo do href/systemId (pega só o "basename")
            String name = systemId;
            if (name == null || name.isBlank()) return null;
            int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
            if (slash >= 0) name = name.substring(slash + 1);

            String path = base + name; // ex.: xsd/tiposComplexos_v1.00.xsd
            try {
                ClassPathResource cpr = new ClassPathResource(path);
                if (!cpr.exists()) return null;
                return new ClasspathLSInput(publicId, systemId, cpr.getInputStream());
            } catch (IOException e) {
                return null;
            }
        }
    }

    /** Implementação simples de LSInput baseada em InputStream */
    static class ClasspathLSInput implements LSInput {
        private final String publicId;
        private final String systemId;
        private InputStream byteStream;

        ClasspathLSInput(String publicId, String systemId, InputStream is) {
            this.publicId = publicId;
            this.systemId = systemId;
            this.byteStream = is;
        }
        @Override public Reader getCharacterStream() { return null; }
        @Override public void setCharacterStream(Reader characterStream) {}
        @Override public InputStream getByteStream() { return byteStream; }
        @Override public void setByteStream(InputStream byteStream) { this.byteStream = byteStream; }
        @Override public String getStringData() { return null; }
        @Override public void setStringData(String stringData) {}
        @Override public String getSystemId() { return systemId; }
        @Override public void setSystemId(String systemId) {}
        @Override public String getPublicId() { return publicId; }
        @Override public void setPublicId(String publicId) {}
        @Override public String getBaseURI() { return null; }
        @Override public void setBaseURI(String baseURI) {}
        @Override public String getEncoding() { return null; }
        @Override public void setEncoding(String encoding) {}
        @Override public boolean getCertifiedText() { return false; }
        @Override public void setCertifiedText(boolean certifiedText) {}
    }
}
