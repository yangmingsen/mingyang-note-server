package top.yms.note.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import top.yms.note.entity.NoteTagEntity;

public interface NoteTagMapper extends BaseMapper<NoteTagEntity> {

    @Delete("DELETE FROM t_note_tag WHERE note_id = #{noteId}")
    int deleteByNoteId(String noteId);

    @Delete("DELETE FROM t_note_tag WHERE tag_id = #{tagId}")
    int deleteByTagId(String tagId);
}
