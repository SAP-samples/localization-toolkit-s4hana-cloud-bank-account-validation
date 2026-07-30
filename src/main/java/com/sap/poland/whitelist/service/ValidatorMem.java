package com.sap.poland.whitelist.service;

import org.apache.commons.codec.binary.Hex;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

class ValidatorMem implements Validator {

    private static final char MASK_PLACEHOLDER_TO_REPLACE = 'Y';
    /**
     * Validation traces contain tax numbers and bank account numbers, so they are logged
     * on the debug level only and stay off in a productive landscape.
     */
    private static final Logger logger = LoggerFactory.getLogger(ValidatorMem.class);
    private final Whitelist _whitelist;


    ValidatorMem(Whitelist whitelist) {
        _whitelist = whitelist;
    }
    
    @Override
    public int validate(String taxNumber, String bankAccount) {
        String date = _whitelist.header.get(Whitelist.GEN_DATE_NAME);
        Meter hashMeter = new Meter();
        Meter dbMeter = new Meter();
        String hash;
        
        int hashCycles = _whitelist.getNumberOfTranformations();
        
        dbMeter.start();
        hash = getHash(taxNumber, bankAccount, date, hashCycles);
        int result = isWhitelisted(hash);
        if(result != RESULT_NOT_FOUND) {
            dbMeter.stop();
            logger.atDebug().log("Found unmasked, db: {}", dbMeter.report());
            return result;
        } else {
            logger.atDebug().log("Not found unmasked, date: {}, cycles: {}", date, hashCycles);
        }
        dbMeter.stop();

        logger.atDebug().log("Masking");
        for(String mask : _whitelist.masks) {
            hashMeter.start();
            String maskedAccount = mask(mask, bankAccount);
            hashMeter.stop();
            if(maskedAccount != null) {
                dbMeter.start();
                hash = getHash(taxNumber, maskedAccount, date, hashCycles);
                result = isWhitelisted(hash);
                if(result != RESULT_NOT_FOUND ) {
                    dbMeter.stop();
                    logger.atDebug().log("Found masked, db: {}", dbMeter.report());
                    return RESULT_VIRTUAL;
                } else {
                    logger.atDebug().log("Not found masked, date: {}, mask: {}", date, mask);
                }
                dbMeter.stop();
            }
        }

        logger.atDebug().log("Not found, db: {}", dbMeter.report());
        return RESULT_NOT_FOUND; //Not Valid;
    }
    
    static class Meter {
        private long _start;
        private long _time;
        private long _runs;
        void start() {
            _start = System.currentTimeMillis();
        }
        void stop() {
            _time += (System.currentTimeMillis() - _start);
        }
        String avg() {
            if(_runs != 0) {
                float avg = ((float) _time) / ((float)_runs);
                return String.valueOf(avg) + " ms";
            }
            return "n/a";
        }
        
        String total() {
            return String.valueOf(_time) +" ms";
        }
        String report() {
            return "Total: " + total() + ", avg: " + avg();
        }
    }
    
    static String mask(String mask, String bankAccount) {
        String maskRegEx = mask.replaceAll("X", ".").replaceAll("Y", ".");
        
        if(!bankAccount.matches(maskRegEx)) {
            return null;
        }
        
        char [] chars = mask.toCharArray();
        for(int i = 0; i < chars.length; i++){
            if(chars[i] == MASK_PLACEHOLDER_TO_REPLACE) {
                chars[i] = bankAccount.charAt(i);
            }
        }
        return new String(chars);
    }
    
    static String sha512(String message, int cycles) throws IllegalStateException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-512");
            byte [] bytes = message.getBytes();
            String result = "";
            for(int i = 0; i < cycles ; i++) {
                 bytes = md.digest(bytes);
                 char [] chars = Hex.encodeHex(bytes);
                 result = new String(chars);
                 bytes = result.getBytes();
            }
            //char [] chars = Hex.encodeHex(bytes);
            //result = new String(chars);
            return result.toLowerCase();

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    } 
    
    static String getHash(String taxNumber, String bankAccount, String date, int hashCycles) {
        String notMasked = date  + taxNumber + bankAccount;
        String hashed = sha512(notMasked, hashCycles);
        return hashed;
    }
    private int isWhitelisted(String hashed) {
        try {
            int index = Arrays.binarySearch(_whitelist.activeTaxpayers, hashed);
            if(index >= 0) {
                return RESULT_ACTIVE;
            }
            logger.atDebug().log("Index active: {}", index);

            index = Arrays.binarySearch(_whitelist.excemptedTaxpayers, hashed);
            logger.atDebug().log("Index exempted: {}", index);

            if( index >= 0 ) {
                return RESULT_EXEMPTED;
            } else {
               return RESULT_NOT_FOUND; 
            }
        } catch (RuntimeException ex) {
            // A lookup failure must not be silently reported as "not whitelisted";
            // record it so the swallowed error is diagnosable.
            logger.warn("Whitelist lookup failed unexpectedly; treating as not found.", ex);
            return RESULT_NOT_FOUND;
        }
    }
    
    
}
