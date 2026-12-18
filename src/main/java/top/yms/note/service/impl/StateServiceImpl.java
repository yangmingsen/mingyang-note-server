package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.yms.note.common.BusinessException;
import top.yms.note.entity.UserStateEntity;
import top.yms.note.mapper.UserStateMapper;
import top.yms.note.service.StateService;
import top.yms.note.util.UserContext;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class StateServiceImpl implements StateService {

    /** 状态快照最大字节数（约 2MB），防止异常超大请求 */
    private static final int MAX_STATE_BYTES = 2 * 1024 * 1024;

    private final UserStateMapper userStateMapper;

    public StateServiceImpl(UserStateMapper userStateMapper) {
        this.userStateMapper = userStateMapper;
    }

    @Override
    public Map<String, Object> getState() {
        String userId = UserContext.getUserId();
        UserStateEntity entity = userStateMapper.selectOne(new LambdaQueryWrapper<UserStateEntity>()
                .eq(UserStateEntity::getId, userId).last("limit 1"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stateJson", entity == null ? null : entity.getStateJson());
        result.put("updateTime", entity == null ? null : entity.getUpdateTime());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveState(String stateJson) {
        if (stateJson == null) throw new BusinessException("stateJson 不能为空");
        if (stateJson.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_STATE_BYTES) {
            throw new BusinessException("状态快照过大");
        }
        String userId = UserContext.getUserId();
        UserStateEntity entity = userStateMapper.selectById(userId);
        if (entity == null) {
            entity = new UserStateEntity();
            entity.setId(userId);
            entity.setStateJson(stateJson);
            userStateMapper.insert(entity);
        } else {
            entity.setStateJson(stateJson);
            userStateMapper.updateById(entity);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stateJson", entity.getStateJson());
        result.put("updateTime", entity.getUpdateTime());
        return result;
    }
}
