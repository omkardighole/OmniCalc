package com.mintues.conv.minutes_converter.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Unified request DTO capturing conversion, compression, PDF Studio, Office, Media, and Archive parameters.
 */
public class FileConversionRequest {

    private String fileId = "";
    private List<String> fileIds = new ArrayList<>();
    private String targetFormat = "png";

    // Image & compression options
    private Integer quality = 85;
    private Integer width;
    private Integer height;
    private boolean maintainAspectRatio = true;
    private Integer rotateDegrees = 0;
    private String flipMode = "NONE";
    private Integer cropX;
    private Integer cropY;
    private Integer cropWidth;
    private Integer cropHeight;

    // PDF Studio options
    private String pdfOperation = "";
    private String pageRange = "";
    private String watermarkText = "";
    private String watermarkImageFileId = "";
    private String password = "";
    private Integer blankPageAfter = 0;
    private Integer blankPageCount = 1;

    // Spreadsheet & Presentation options
    private Integer sheetIndex;
    private boolean allSheets = false;
    private String slideRange = "";

    // Audio & Video (FFmpeg) options
    private String bitrate = "192k";
    private Integer sampleRate = 44100;
    private String resolution = "";
    private Integer fps;
    private String startTime = "";
    private String durationSeconds = "";

    // Developer / Text conversion options
    private String rawText = "";
    private String devOperation = "";

    public String getFileId() {
        return fileId;
    }

    public void setFileId(String fileId) {
        this.fileId = fileId;
    }

    public List<String> getFileIds() {
        return fileIds;
    }

    public void setFileIds(List<String> fileIds) {
        this.fileIds = fileIds;
    }

    public String getTargetFormat() {
        return targetFormat;
    }

    public void setTargetFormat(String targetFormat) {
        this.targetFormat = targetFormat;
    }

    public Integer getQuality() {
        return quality;
    }

    public void setQuality(Integer quality) {
        this.quality = quality;
    }

    public Integer getWidth() {
        return width;
    }

    public void setWidth(Integer width) {
        this.width = width;
    }

    public Integer getHeight() {
        return height;
    }

    public void setHeight(Integer height) {
        this.height = height;
    }

    public boolean isMaintainAspectRatio() {
        return maintainAspectRatio;
    }

    public void setMaintainAspectRatio(boolean maintainAspectRatio) {
        this.maintainAspectRatio = maintainAspectRatio;
    }

    public Integer getRotateDegrees() {
        return rotateDegrees;
    }

    public void setRotateDegrees(Integer rotateDegrees) {
        this.rotateDegrees = rotateDegrees;
    }

    public String getFlipMode() {
        return flipMode;
    }

    public void setFlipMode(String flipMode) {
        this.flipMode = flipMode;
    }

    public Integer getCropX() {
        return cropX;
    }

    public void setCropX(Integer cropX) {
        this.cropX = cropX;
    }

    public Integer getCropY() {
        return cropY;
    }

    public void setCropY(Integer cropY) {
        this.cropY = cropY;
    }

    public Integer getCropWidth() {
        return cropWidth;
    }

    public void setCropWidth(Integer cropWidth) {
        this.cropWidth = cropWidth;
    }

    public Integer getCropHeight() {
        return cropHeight;
    }

    public void setCropHeight(Integer cropHeight) {
        this.cropHeight = cropHeight;
    }

    public String getPdfOperation() {
        return pdfOperation;
    }

    public void setPdfOperation(String pdfOperation) {
        this.pdfOperation = pdfOperation;
    }

    public String getPageRange() {
        return pageRange;
    }

    public void setPageRange(String pageRange) {
        this.pageRange = pageRange;
    }

    public String getWatermarkText() {
        return watermarkText;
    }

    public void setWatermarkText(String watermarkText) {
        this.watermarkText = watermarkText;
    }

    public String getWatermarkImageFileId() {
        return watermarkImageFileId;
    }

    public void setWatermarkImageFileId(String watermarkImageFileId) {
        this.watermarkImageFileId = watermarkImageFileId;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Integer getBlankPageAfter() {
        return blankPageAfter;
    }

    public void setBlankPageAfter(Integer blankPageAfter) {
        this.blankPageAfter = blankPageAfter;
    }

    public Integer getBlankPageCount() {
        return blankPageCount;
    }

    public void setBlankPageCount(Integer blankPageCount) {
        this.blankPageCount = blankPageCount;
    }

    public Integer getSheetIndex() {
        return sheetIndex;
    }

    public void setSheetIndex(Integer sheetIndex) {
        this.sheetIndex = sheetIndex;
    }

    public boolean isAllSheets() {
        return allSheets;
    }

    public void setAllSheets(boolean allSheets) {
        this.allSheets = allSheets;
    }

    public String getSlideRange() {
        return slideRange;
    }

    public void setSlideRange(String slideRange) {
        this.slideRange = slideRange;
    }

    public String getBitrate() {
        return bitrate;
    }

    public void setBitrate(String bitrate) {
        this.bitrate = bitrate;
    }

    public Integer getSampleRate() {
        return sampleRate;
    }

    public void setSampleRate(Integer sampleRate) {
        this.sampleRate = sampleRate;
    }

    public String getResolution() {
        return resolution;
    }

    public void setResolution(String resolution) {
        this.resolution = resolution;
    }

    public Integer getFps() {
        return fps;
    }

    public void setFps(Integer fps) {
        this.fps = fps;
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public String getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(String durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public String getRawText() {
        return rawText;
    }

    public void setRawText(String rawText) {
        this.rawText = rawText;
    }

    public String getDevOperation() {
        return devOperation;
    }

    public void setDevOperation(String devOperation) {
        this.devOperation = devOperation;
    }
}
