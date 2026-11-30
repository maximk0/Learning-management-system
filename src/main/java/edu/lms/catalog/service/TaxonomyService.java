package edu.lms.catalog.service;

import edu.lms.catalog.dto.CatalogDtos.NameInput;
import edu.lms.catalog.dto.CatalogDtos.Named;
import edu.lms.catalog.entity.Category;
import edu.lms.catalog.entity.Tag;
import edu.lms.catalog.repository.CategoryRepository;
import edu.lms.catalog.repository.TagRepository;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.users.entity.Role;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TaxonomyService {
    private final CategoryRepository categories;
    private final TagRepository tags;

    public TaxonomyService(CategoryRepository categories, TagRepository tags) {
        this.categories = categories;
        this.tags = tags;
    }

    public List<Named> categories() {
        return categories.findAllByOrderByName().stream().map(TaxonomyService::view).toList();
    }

    public Named category(long id) {
        return view(requireCategory(id));
    }

    @Transactional
    public Named createCategory(Actor actor, NameInput input) {
        actor.require(Role.ADMIN);
        Category entity = new Category();
        entity.setName(input.name().strip());
        return view(categories.save(entity));
    }

    @Transactional
    public Named updateCategory(Actor actor, long id, NameInput input) {
        actor.require(Role.ADMIN);
        Category entity = requireCategory(id);
        entity.setName(input.name().strip());
        return view(entity);
    }

    @Transactional
    public void deleteCategory(Actor actor, long id) {
        actor.require(Role.ADMIN);
        categories.delete(requireCategory(id));
    }

    private Category requireCategory(long id) {
        return categories.findById(id).orElseThrow(() -> ApiProblem.missing("Category"));
    }

    private static Named view(Category entity) {
        return new Named(entity.getId(), entity.getName());
    }

    public List<Named> tags() {
        return tags.findAllByOrderByName().stream().map(TaxonomyService::view).toList();
    }

    public Named tag(long id) {
        return view(requireTag(id));
    }

    @Transactional
    public Named createTag(Actor actor, NameInput input) {
        actor.require(Role.ADMIN);
        Tag entity = new Tag();
        entity.setName(input.name().strip());
        return view(tags.save(entity));
    }

    @Transactional
    public Named updateTag(Actor actor, long id, NameInput input) {
        actor.require(Role.ADMIN);
        Tag entity = requireTag(id);
        entity.setName(input.name().strip());
        return view(entity);
    }

    @Transactional
    public void deleteTag(Actor actor, long id) {
        actor.require(Role.ADMIN);
        tags.delete(requireTag(id));
    }

    private Tag requireTag(long id) {
        return tags.findById(id).orElseThrow(() -> ApiProblem.missing("Tag"));
    }

    private static Named view(Tag entity) {
        return new Named(entity.getId(), entity.getName());
    }
}
