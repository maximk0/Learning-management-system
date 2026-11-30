package edu.lms.common.api;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class PlatformErrorController implements ErrorController {
    private final ApiErrors errors;

    public PlatformErrorController(ApiErrors errors) {
        this.errors = errors;
    }

    @RequestMapping("/error")
    public Object error(HttpServletRequest request) {
        Object originalPath = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        Object rawStatus = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        HttpStatus status = rawStatus instanceof Integer value ? HttpStatus.resolve(value) : null;
        if (status == null) {
            status = HttpStatus.NOT_FOUND;
        }
        String message = status.is5xxServerError() ? "The request could not be completed" : status.getReasonPhrase();
        if (originalPath instanceof String path && path.startsWith(request.getContextPath() + "/api")) {
            return ResponseEntity.status(status).body(errors.body(new ApiProblem(status, status.name(), message),
                    request, Map.of()));
        }
        ModelAndView view = new ModelAndView("problem");
        view.setStatus(status);
        view.addObject("message", message);
        return view;
    }
}
