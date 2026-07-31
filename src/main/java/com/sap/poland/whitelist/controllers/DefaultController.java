package com.sap.poland.whitelist.controllers;

import com.sap.poland.whitelist.service.WhitelistService;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.web.bind.annotation.*;

@RequestMapping("/")
@RestController
@Singleton
@SpringBootApplication
@ComponentScan("com.sap.poland")
public class DefaultController {
    private static final Logger logger = LoggerFactory.getLogger(DefaultController.class);

    /**
     * Upper bound on the raw request payload size, checked before the XML is parsed,
     * to cap memory and CPU spent on a single call (CWE-400). Tune to your batch sizes.
     */
    private static final int MAX_REQUEST_CHARS = 20 * 1024 * 1024;

    private final WhitelistService _service;

    @Autowired
    DefaultController(WhitelistService service) {
        _service = service;
        logger.atDebug().log("Controller: {}", service.getClass());
    }


    public static void main(String[] args) {
        SpringApplication.run(DefaultController.class, args);
    }


    @PostMapping("/validate2")
    @ResponseBody
    public String validate2(@RequestBody() String request) throws Exception {
        return validate(request);
    }

    @GetMapping("/validate")
    @ResponseBody 
    public String validate(@RequestBody() String request) throws Exception {
        try {
            if (request != null && request.length() > MAX_REQUEST_CHARS) {
                throw new BadRequestException("Request exceeds the maximum allowed size.");
            }
            return _service.validate(request);
        } catch (NotFoundException nfEx) {
            // Client-facing 4xx: log at warn (no stack trace) so there is a server-side
            // trace, then return the error to the caller.
            logger.warn("Validation not found: {}", nfEx.getMessage());
            return nfEx.getMessage();
        } catch (BadRequestException brEx) {
            logger.warn("Bad validation request: {}", brEx.getMessage());
            return brEx.getMessage();
        } catch (Exception ex) {
            // Do not leak the stack trace to the caller (CWE-209); log it server-side
            // and return a generic error to the client.
            logger.error("Validation failed.", ex);
            return "<Error>Validation failed.</Error>";
        }
    }

    @GetMapping("/download")
    public String download() {
        return _service.downloadWhitelist();
    }

    @PostMapping("/download2")
    public String download2() throws Exception {
        return download();
    }

}