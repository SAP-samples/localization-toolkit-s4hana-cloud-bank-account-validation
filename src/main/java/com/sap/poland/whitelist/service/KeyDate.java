package com.sap.poland.whitelist.service;

import java.time.LocalDateTime;
import java.time.ZoneId;

public class KeyDate {
    /** The list of VAT payers is published per Polish calendar day, regardless of the container time zone. */
    private static final ZoneId PUBLICATION_ZONE = ZoneId.of("Europe/Warsaw");

    LocalDateTime _dateTime;

    public KeyDate(LocalDateTime dateTime) {
        _dateTime = dateTime;
    }

    static KeyDate now() {
        LocalDateTime date = LocalDateTime.now(PUBLICATION_ZONE);
        return new KeyDate(date);
    }
    
    String yyyyMMdd(){
        int month = _dateTime.getMonthValue();
        int day = _dateTime.getDayOfMonth();
        String year = String.valueOf(_dateTime.getYear());
        
        return year + twoDigits(month) + twoDigits(day);
    }
    
    private static String twoDigits(int num){
        return num < 10 ? "0" + String.valueOf(num) : String.valueOf(num);
    }
}
