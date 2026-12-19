package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import top.yms.note.entity.SysConfigEntity;
import top.yms.note.mapper.SysConfigMapper;
import top.yms.note.service.SysConfigService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SysConfigServiceImpl implements SysConfigService {

    private final SysConfigMapper sysConfigMapper;

    public SysConfigServiceImpl(SysConfigMapper sysConfigMapper) {
        this.sysConfigMapper = sysConfigMapper;
    }

    @Override
    public Map<String, String> getConfigs() {
        List<SysConfigEntity> list = sysConfigMapper.selectList(
                new LambdaQueryWrapper<SysConfigEntity>().orderByAsc(SysConfigEntity::getConfigKey));
        Map<String, String> result = new LinkedHashMap<>();
        for (SysConfigEntity e : list) {
            result.put(e.getConfigKey(), e.getConfigValue());
        }
        return result;
    }
}
