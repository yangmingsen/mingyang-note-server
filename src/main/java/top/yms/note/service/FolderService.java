package top.yms.note.service;

import top.yms.note.dto.FolderDTO;
import top.yms.note.entity.FolderEntity;

import java.util.List;

public interface FolderService {
    List<FolderEntity> tree();
    FolderEntity create(FolderDTO.SaveRequest req);
    FolderEntity update(String id, FolderDTO.SaveRequest req);
    void delete(String id);
}
