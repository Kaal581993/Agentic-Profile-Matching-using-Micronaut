package com.airtribe.recruiter.infrastructure.parser;

import com.airtribe.recruiter.domain.port.DocumentParserPort;
import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import jakarta.inject.Singleton;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

@Singleton
public class TikaResumeParser implements DocumentParserPort {

    private final AutoDetectParser parser = new AutoDetectParser();

    @Override
    public ParsedResume parse(Path safePath) {
        if (safePath == null || !Files.exists(safePath) || !Files.isRegularFile(safePath)) {
            throw new ResumeParsingException("Resume file does not exist or is not a regular file: " + safePath);
        }

        try {
            if (Files.size(safePath) == 0L) {
                throw new ResumeParsingException("Resume file is empty (0 bytes): " + safePath);
            }
        } catch (IOException e) {
            throw new ResumeParsingException("Failed to read file size for: " + safePath, e);
        }

        Metadata tikaMeta = new Metadata();
        tikaMeta.set("resourceName", safePath.getFileName().toString());
        try (TikaInputStream stream = TikaInputStream.get(safePath, tikaMeta)) {
            BodyContentHandler handler = new BodyContentHandler(-1);
            ParseContext context = new ParseContext();

            parser.parse(stream, handler, tikaMeta, context);
            String fullText = handler.toString() == null ? "" : handler.toString().trim();

            if (fullText.isBlank()) {
                throw new ResumeParsingException("Extracted text is blank for resume: " + safePath);
            }

            Map<String, String> metadata = new HashMap<>();
            for (String name : tikaMeta.names()) {
                String value = tikaMeta.get(name);
                if (value != null && !value.isBlank()) {
                    metadata.put(name, value);
                }
            }

            return new ParsedResume(safePath.toString(), fullText, metadata);
        } catch (ResumeParsingException e) {
            throw e;
        } catch (Exception e) {
            throw new ResumeParsingException("Corrupt or unreadable resume file: " + safePath, e);
        }
    }
}
