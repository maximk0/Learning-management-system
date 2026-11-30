package edu.lms.catalog.controller;

import edu.lms.catalog.dto.CatalogDtos.*;
import edu.lms.catalog.service.CatalogService;
import edu.lms.catalog.service.TaxonomyService;
import edu.lms.common.api.Responses;
import edu.lms.common.security.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class CatalogController {
    private final CatalogService catalog;
    private final TaxonomyService taxonomy;
    private final CurrentActor actor;

    public CatalogController(CatalogService catalog, TaxonomyService taxonomy, CurrentActor actor) {
        this.catalog = catalog;
        this.taxonomy = taxonomy;
        this.actor = actor;
    }

    @GetMapping("/courses")
    public CoursePage courses(@RequestParam(defaultValue = "") @Size(max = 160) String search,
                              @RequestParam(required = false) Long categoryId,
                              @RequestParam(required = false) Long teacherId,
                              @RequestParam(required = false) Long tagId,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size,
                              @RequestParam(defaultValue = "title") String sort,
                              @RequestParam(defaultValue = "false") boolean descending) {
        return catalog.page(actor.optional(), search, categoryId, teacherId, tagId, page, size, sort, descending);
    }

    @GetMapping("/courses/{id}")
    public CourseView course(@PathVariable long id) {
        return catalog.course(actor.optional(), id);
    }

    @GetMapping("/courses/{id}/structure")
    public Structure structure(@PathVariable long id) {
        return catalog.structure(actor.required(), id);
    }

    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<CourseView> createCourse(@Valid @RequestBody CourseInput input) {
        CourseView view = catalog.create(actor.required(), input);
        return Responses.created("/courses/" + view.id(), view);
    }

    @PutMapping("/courses/{id}")
    public CourseView updateCourse(@PathVariable long id, @Valid @RequestBody CourseInput input) {
        return catalog.update(actor.required(), id, input);
    }

    @PutMapping("/courses/{id}/tags")
    public CourseView tags(@PathVariable long id, @Valid @RequestBody TagsInput input) {
        return catalog.setTags(actor.required(), id, input);
    }

    @PostMapping("/courses/{id}/publish")
    public CourseView publish(@PathVariable long id) {
        return catalog.publish(actor.required(), id);
    }

    @PostMapping("/courses/{id}/archive")
    public CourseView archive(@PathVariable long id) {
        return catalog.archive(actor.required(), id);
    }

    @DeleteMapping("/courses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteCourse(@PathVariable long id) {
        catalog.delete(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/courses/{id}/modules")
    public List<ModuleView> modules(@PathVariable long id) {
        return catalog.modules(actor.required(), id);
    }

    @PostMapping("/courses/{id}/modules")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ModuleView> createModule(@PathVariable long id, @Valid @RequestBody ModuleInput input) {
        ModuleView view = catalog.createModule(actor.required(), id, input);
        return Responses.created("/modules/" + view.id(), view);
    }

    @GetMapping("/modules/{id}")
    public ModuleView module(@PathVariable long id) {
        return catalog.module(actor.required(), id);
    }

    @PutMapping("/modules/{id}")
    public ModuleView updateModule(@PathVariable long id, @Valid @RequestBody ModuleInput input) {
        return catalog.updateModule(actor.required(), id, input);
    }

    @DeleteMapping("/modules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteModule(@PathVariable long id) {
        catalog.deleteModule(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/modules/{id}/lessons")
    public List<LessonView> lessons(@PathVariable long id) {
        return catalog.lessons(actor.required(), id);
    }

    @PostMapping("/modules/{id}/lessons")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<LessonView> createLesson(@PathVariable long id, @Valid @RequestBody LessonInput input) {
        LessonView view = catalog.createLesson(actor.required(), id, input);
        return Responses.created("/lessons/" + view.id(), view);
    }

    @GetMapping("/lessons/{id}")
    public LessonView lesson(@PathVariable long id) {
        return catalog.lesson(actor.required(), id);
    }

    @PutMapping("/lessons/{id}")
    public LessonView updateLesson(@PathVariable long id, @Valid @RequestBody LessonInput input) {
        return catalog.updateLesson(actor.required(), id, input);
    }

    @DeleteMapping("/lessons/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteLesson(@PathVariable long id) {
        catalog.deleteLesson(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/categories")
    public List<Named> categories() {
        return taxonomy.categories();
    }

    @GetMapping("/categories/{id}")
    public Named category(@PathVariable long id) {
        return taxonomy.category(id);
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<Named> createCategory(@Valid @RequestBody NameInput input) {
        Named item = taxonomy.createCategory(actor.required(), input);
        return Responses.created("/categories/" + item.id(), item);
    }

    @PutMapping("/categories/{id}")
    public Named updateCategory(@PathVariable long id, @Valid @RequestBody NameInput input) {
        return taxonomy.updateCategory(actor.required(), id, input);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteCategory(@PathVariable long id) {
        taxonomy.deleteCategory(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tags")
    public List<Named> tags() {
        return taxonomy.tags();
    }

    @GetMapping("/tags/{id}")
    public Named tag(@PathVariable long id) {
        return taxonomy.tag(id);
    }

    @PostMapping("/tags")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<Named> createTag(@Valid @RequestBody NameInput input) {
        Named item = taxonomy.createTag(actor.required(), input);
        return Responses.created("/tags/" + item.id(), item);
    }

    @PutMapping("/tags/{id}")
    public Named updateTag(@PathVariable long id, @Valid @RequestBody NameInput input) {
        return taxonomy.updateTag(actor.required(), id, input);
    }

    @DeleteMapping("/tags/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteTag(@PathVariable long id) {
        taxonomy.deleteTag(actor.required(), id);
        return ResponseEntity.noContent().build();
    }
}
