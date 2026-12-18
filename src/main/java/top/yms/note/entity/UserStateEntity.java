package top.yms.note.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户 UI 状态快照（布局、当前视图、当前笔记等）。
 *
 * <p>每个用户一行，user_id 即主键（与 BaseEntity.id 复用）。state_json 存放前端
 * 序列化的状态对象；浏览器 localStorage 命中时优先用本地缓存，缺失再回源到此表。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_user_state")
public class UserStateEntity extends BaseEntity {

    /** 前端 UI 状态快照（JSON 字符串） */
    private String stateJson;
}
