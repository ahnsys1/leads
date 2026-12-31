package com.leads.platform.opportunity.domain;

public record DocumentDownload(String fileName, String contentType, byte[] data) {}
