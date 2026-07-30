package com.sap.poland.whitelist.service;

import com.sap.poland.whitelist.controllers.BadRequestException;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for {@link WhitelistServiceImpl#performValidation} covering the response shape
 * for a matching / non-matching pair and the XXE hardening of the request parser.
 */
class WhitelistServiceImplTest {

    private static final String BANK_ACCOUNT = "88103015080000000500754001";
    private static final String GEN_DATE = "20201010";
    private static final String CHECKSUM = "ABCD";
    private static final String CHECKSUM_METHOD = "SHA512";

    /**
     * Stub validator matching the Request1/Response1 fixtures: tax number "2" is an
     * active taxpayer, everything else is not whitelisted.
     */
    private static final Validator STUB_VALIDATOR =
            (taxNumber, bankAccount) -> "2".equals(taxNumber)
                    ? Validator.RESULT_ACTIVE
                    : Validator.RESULT_NOT_FOUND;

    private WhitelistServiceImpl newServiceWithWhitelist() throws Exception {
        WhitelistServiceImpl service = new WhitelistServiceImpl(null);

        Whitelist whitelist = new Whitelist();
        whitelist.header = new HashMap<>();
        whitelist.header.put(Whitelist.GEN_DATE_NAME, GEN_DATE);
        whitelist.setCheckSum(CHECKSUM, CHECKSUM_METHOD);

        Field field = WhitelistServiceImpl.class.getDeclaredField("_whitelist");
        field.setAccessible(true);
        field.set(service, whitelist);
        return service;
    }

    private String readResource(String name) throws Exception {
        try (InputStream in = getClass().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("Missing test resource: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private Element findResponseByTaxNo(List<Element> responses, String taxNo) {
        return responses.stream()
                .filter(r -> taxNo.equals(XMLUtils.getValueOfFirstChild(r, "TaxNo")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No response for TaxNo " + taxNo));
    }

    @Test
    void performValidation_producesResultForEachRequest() throws Exception {
        WhitelistServiceImpl service = newServiceWithWhitelist();
        String request = readResource("Request1.xml");

        String responseXml = service.performValidation(STUB_VALIDATOR, request);

        Document response = XMLUtils.createDocumentFromString(responseXml);
        Element root = response.getDocumentElement();
        assertEquals("ValResponses", root.getNodeName());

        List<Element> results = XMLUtils.getChildElements(root, "Res");
        assertEquals(2, results.size());

        // Active taxpayer: valid, with date, checksum and type.
        Element active = findResponseByTaxNo(results, "2");
        assertEquals(BANK_ACCOUNT, XMLUtils.getValueOfFirstChild(active, "BA"));
        assertEquals("1", XMLUtils.getValueOfFirstChild(active, "Valid"));
        assertEquals(GEN_DATE, XMLUtils.getValueOfFirstChild(active, "Date"));
        assertEquals(CHECKSUM, XMLUtils.getValueOfFirstChild(active, "FileChecksum"));
        assertEquals(CHECKSUM_METHOD,
                XMLUtils.getFirstChild(active, "FileChecksum").getAttribute("method"));
        assertEquals("Active", XMLUtils.getValueOfFirstChild(active, "Type"));

        // Not whitelisted: only the negative result, no date/checksum/type.
        Element notFound = findResponseByTaxNo(results, "1");
        assertEquals(BANK_ACCOUNT, XMLUtils.getValueOfFirstChild(notFound, "BA"));
        assertEquals("0", XMLUtils.getValueOfFirstChild(notFound, "Valid"));
        assertNull(XMLUtils.getFirstChild(notFound, "Date"));
        assertNull(XMLUtils.getFirstChild(notFound, "FileChecksum"));
        assertNull(XMLUtils.getFirstChild(notFound, "Type"));
    }

    @Test
    void performValidation_rejectsWrongRootElement() throws Exception {
        WhitelistServiceImpl service = newServiceWithWhitelist();
        String request = "<Wrong><Req><BA>" + BANK_ACCOUNT + "</BA><TaxNo>2</TaxNo></Req></Wrong>";

        assertThrows(BadRequestException.class,
                () -> service.performValidation(STUB_VALIDATOR, request));
    }

    @Test
    void performValidation_doesNotResolveExternalEntities() throws Exception {
        WhitelistServiceImpl service = newServiceWithWhitelist();
        // A DOCTYPE with an external entity must be rejected outright (XXE hardening),
        // never resolved into the bank account value.
        String malicious =
                "<?xml version=\"1.0\"?>"
                + "<!DOCTYPE ValRequests [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                + "<ValRequests><Req><BA>&xxe;</BA><TaxNo>2</TaxNo></Req></ValRequests>";

        assertThrows(BadRequestException.class,
                () -> service.performValidation(STUB_VALIDATOR, malicious));
    }
}
