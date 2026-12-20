package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.yms.note.common.BusinessException;
import top.yms.note.common.ErrorCode;
import top.yms.note.dto.CryptoKeyDTO;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteVersionEntity;
import top.yms.note.entity.UserCryptoKeyEntity;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.mapper.NoteVersionMapper;
import top.yms.note.mapper.UserCryptoKeyMapper;
import top.yms.note.service.AccessLogService;
import top.yms.note.service.CryptoKeyService;
import top.yms.note.service.SearchService;
import top.yms.note.util.AesUtil;
import top.yms.note.util.UserContext;

import java.util.Date;
import java.util.List;

@Service
public class CryptoKeyServiceImpl implements CryptoKeyService {

    private static final String FILE_TYPE = "file";

    private final UserCryptoKeyMapper userCryptoKeyMapper;
    private final NoteMapper noteMapper;
    private final NoteVersionMapper noteVersionMapper;
    private final SearchService searchService;
    private final AccessLogService accessLogService;

    @Value("${note.crypto.master-key:mingyang-note-dev-master-key-please-change}")
    private String masterKey;

    public CryptoKeyServiceImpl(UserCryptoKeyMapper userCryptoKeyMapper, NoteMapper noteMapper,
                                NoteVersionMapper noteVersionMapper, SearchService searchService,
                                AccessLogService accessLogService) {
        this.userCryptoKeyMapper = userCryptoKeyMapper;
        this.noteMapper = noteMapper;
        this.noteVersionMapper = noteVersionMapper;
        this.searchService = searchService;
        this.accessLogService = accessLogService;
    }

    @Override
    public boolean hasKey() {
        return row() != null;
    }

    @Override
    public String currentKey() {
        UserCryptoKeyEntity row = row();
        if (row == null) return null;
        return AesUtil.decrypt(row.getKeyCipher(), masterKey);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setOrRotate(CryptoKeyDTO req) {
        String userId = requireUserId();
        String newKey = req == null ? null : req.getNewKey();
        if (newKey == null || newKey.isBlank()) throw new BusinessException("新的加密密钥不能为空");

        UserCryptoKeyEntity existing = row();
        if (existing == null) {
            UserCryptoKeyEntity row = new UserCryptoKeyEntity();
            row.setUserId(userId);
            row.setKeyCipher(AesUtil.encrypt(newKey, masterKey));
            row.setKeyCheck(AesUtil.sha256Hex(newKey));
            row.setCreateTime(new Date());
            row.setUpdateTime(new Date());
            userCryptoKeyMapper.insert(row);
            accessLogService.log("SET_KEY", "key", userId, true, null);
            return;
        }

        String oldKey = req.getOldKey();
        if (oldKey == null || oldKey.isBlank()
                || !AesUtil.sha256Hex(oldKey).equals(existing.getKeyCheck())) {
            accessLogService.log("ROTATE_KEY", "key", userId, false, "旧密钥错误");
            throw new BusinessException(ErrorCode.INVALID_CRYPTO_KEY, "原加密密钥错误");
        }

        String decryptedOldKey = AesUtil.decrypt(existing.getKeyCipher(), masterKey);
        reencryptAll(decryptedOldKey, newKey);

        existing.setKeyCipher(AesUtil.encrypt(newKey, masterKey));
        existing.setKeyCheck(AesUtil.sha256Hex(newKey));
        existing.setUpdateTime(new Date());
        userCryptoKeyMapper.updateById(existing);
        accessLogService.log("ROTATE_KEY", "key", userId, true, null);
    }

    @Override
    public void encryptFields(NoteEntity note) {
        if (!shouldTouch(note)) return;
        String key = requireKey();
        note.setContent(AesUtil.encrypt(note.getContent(), key));
        note.setSummary(AesUtil.encrypt(note.getSummary(), key));
    }

    @Override
    public void decryptFields(NoteEntity note) {
        if (!shouldTouch(note)) return;
        String key = requireKey();
        note.setContent(AesUtil.decrypt(note.getContent(), key));
        note.setSummary(AesUtil.decrypt(note.getSummary(), key));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void encryptNoteAndVersions(NoteEntity note) {
        if (!shouldTouch(note)) return;
        String key = requireKey();
        encryptWithKey(note, key);
        noteMapper.updateById(note);
        List<NoteVersionEntity> versions = versionsOf(note.getId());
        for (NoteVersionEntity version : versions) {
            version.setContent(AesUtil.encrypt(version.getContent(), key));
            version.setSummary(AesUtil.encrypt(version.getSummary(), key));
            noteVersionMapper.updateById(version);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void decryptNoteAndVersions(NoteEntity note) {
        if (!shouldTouch(note)) return;
        String key = requireKey();
        decryptWithKey(note, key);
        noteMapper.updateById(note);
        List<NoteVersionEntity> versions = versionsOf(note.getId());
        for (NoteVersionEntity version : versions) {
            version.setContent(AesUtil.decrypt(version.getContent(), key));
            version.setSummary(AesUtil.decrypt(version.getSummary(), key));
            noteVersionMapper.updateById(version);
        }
    }

    @Override
    public void decryptVersion(NoteVersionEntity version) {
        if (version == null) return;
        String key = requireKey();
        version.setContent(AesUtil.decrypt(version.getContent(), key));
        version.setSummary(AesUtil.decrypt(version.getSummary(), key));
    }

    private void reencryptAll(String oldKey, String newKey) {
        String userId = requireUserId();
        List<NoteEntity> notes = noteMapper.selectList(new LambdaQueryWrapper<NoteEntity>()
                .eq(NoteEntity::getUserId, userId)
                .eq(NoteEntity::getIsLocked, 1));
        for (NoteEntity note : notes) {
            if (FILE_TYPE.equals(note.getNoteType())) continue;
            note.setContent(AesUtil.decrypt(note.getContent(), oldKey));
            note.setSummary(AesUtil.decrypt(note.getSummary(), oldKey));
            // 加密笔记不入全文索引，轮换密钥时确保旧索引被清除
            searchService.indexNote(note);
            note.setContent(AesUtil.encrypt(note.getContent(), newKey));
            note.setSummary(AesUtil.encrypt(note.getSummary(), newKey));
            noteMapper.updateById(note);
        }

        List<NoteVersionEntity> versions = noteVersionMapper.selectList(new LambdaQueryWrapper<NoteVersionEntity>()
                .eq(NoteVersionEntity::getUserId, userId));
        for (NoteVersionEntity version : versions) {
            version.setContent(AesUtil.encrypt(AesUtil.decrypt(version.getContent(), oldKey), newKey));
            version.setSummary(AesUtil.encrypt(AesUtil.decrypt(version.getSummary(), oldKey), newKey));
            noteVersionMapper.updateById(version);
        }
    }

    private void encryptWithKey(NoteEntity note, String key) {
        note.setContent(AesUtil.encrypt(note.getContent(), key));
        note.setSummary(AesUtil.encrypt(note.getSummary(), key));
    }

    private void decryptWithKey(NoteEntity note, String key) {
        note.setContent(AesUtil.decrypt(note.getContent(), key));
        note.setSummary(AesUtil.decrypt(note.getSummary(), key));
    }

    private List<NoteVersionEntity> versionsOf(String noteId) {
        return noteVersionMapper.selectList(new LambdaQueryWrapper<NoteVersionEntity>()
                .eq(NoteVersionEntity::getNoteId, noteId));
    }

    private boolean shouldTouch(NoteEntity note) {
        return note != null && note.getIsLocked() != null && note.getIsLocked() == 1
                && !FILE_TYPE.equals(note.getNoteType());
    }

    private String requireKey() {
        String key = currentKey();
        if (key == null) throw new BusinessException(ErrorCode.INVALID_CRYPTO_KEY, "请先设置笔记加密密钥");
        return key;
    }

    private UserCryptoKeyEntity row() {
        String userId = UserContext.getUserId();
        if (userId == null || userId.isBlank()) return null;
        return userCryptoKeyMapper.selectById(userId);
    }

    private String requireUserId() {
        String userId = UserContext.getUserId();
        if (userId == null || userId.isBlank()) throw new BusinessException(401, "未登录");
        return userId;
    }
}
