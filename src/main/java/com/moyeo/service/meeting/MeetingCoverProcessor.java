package com.moyeo.service.meeting;

import com.moyeo.global.image.ImageUploadProcessor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class MeetingCoverProcessor {

    private final ImageUploadProcessor processor;

    public MeetingCoverProcessor(MeetingCoverProperties properties) {
        this.processor = new ImageUploadProcessor(new ImageUploadProcessor.Limits(
                properties.maxUploadSize().toBytes(), properties.maxWidth(), properties.maxHeight(),
                properties.maxSourceWidth(), properties.maxSourceHeight(), properties.maxSourcePixels(),
                properties.jpegQuality()
        ));
    }

    public byte[] resizeToJpeg(MultipartFile source) {
        return processor.resizeToJpeg(source);
    }
}
