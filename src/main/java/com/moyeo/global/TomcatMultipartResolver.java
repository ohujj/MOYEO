package com.moyeo.global;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.Part;
import org.apache.tomcat.util.http.fileupload.MultipartStream;
import org.apache.tomcat.util.http.fileupload.MultipartStream.IllegalBoundaryException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.web.servlet.MultipartProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;
import org.springframework.web.servlet.DispatcherServlet;

import java.io.IOException;
import java.util.Collection;

@Component(DispatcherServlet.MULTIPART_RESOLVER_BEAN_NAME)
@ConditionalOnProperty(name = "spring.servlet.multipart.enabled", matchIfMissing = true)
public class TomcatMultipartResolver extends StandardServletMultipartResolver {

    public TomcatMultipartResolver(MultipartProperties properties) {
        setResolveLazily(properties.isResolveLazily());
        setStrictServletCompliance(properties.isStrictServletCompliance());
    }

    @Override
    public MultipartHttpServletRequest resolveMultipart(HttpServletRequest request) {
        return super.resolveMultipart(new HttpServletRequestWrapper(request) {
            @Override
            public Collection<Part> getParts() throws IOException, ServletException {
                try {
                    return super.getParts();
                } catch (NullPointerException exception) {
                    StackTraceElement[] frames = exception.getStackTrace();
                    // Tomcat throws a null-pointer exception for a missing nested boundary.
                    // The JVM may omit its stack. Interpret that case only at the parser call.
                    if (frames.length == 0 || isTomcatSetBoundary(frames[0])) {
                        var malformed = new IllegalBoundaryException("Missing nested multipart boundary");
                        malformed.initCause(exception);
                        throw malformed;
                    }
                    throw exception;
                }
            }
        });
    }

    private static boolean isTomcatSetBoundary(StackTraceElement frame) {
        return MultipartStream.class.getName().equals(frame.getClassName()) && "setBoundary".equals(frame.getMethodName());
    }
}
