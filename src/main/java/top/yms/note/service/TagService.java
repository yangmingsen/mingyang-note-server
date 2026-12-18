package top.yms.note.service;

import top.yms.note.entity.TagEntity;

import java.util.List;

public interface TagService {
    List<TagEntity> list();
    TagEntity create(String name);
    void delete(String id);
}
