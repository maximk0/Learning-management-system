package edu.lms.web;

import edu.lms.common.api.ApiProblem;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;

@ControllerAdvice(assignableTypes = BrowserController.class)
public class BrowserErrors {
    @ExceptionHandler(ApiProblem.class)
    ModelAndView problem(ApiProblem problem) {
        if (problem.status() == org.springframework.http.HttpStatus.UNAUTHORIZED) {
            return new ModelAndView("redirect:/login");
        }
        ModelAndView view = new ModelAndView("problem");
        view.setStatus(problem.status());
        view.addObject("message", problem.getMessage());
        return view;
    }

    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    ModelAndView conflict() {
        return problem(ApiProblem.conflict("The change conflicts with existing data or another operation"));
    }

    @ExceptionHandler({ServletRequestBindingException.class, MethodArgumentTypeMismatchException.class})
    ModelAndView invalid() {
        return problem(ApiProblem.invalid("Check the form fields and try again"));
    }
}
