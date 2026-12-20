package top.yms.note.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import top.yms.note.common.BusinessException;
import top.yms.note.common.ErrorCode;
import top.yms.note.dto.UnlockResultVO;
import top.yms.note.entity.FolderEntity;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.UnlockTokenEntity;
import top.yms.note.mapper.FolderMapper;
import top.yms.note.mapper.NoteMapper;
import top.yms.note.mapper.UnlockTokenMapper;
import top.yms.note.service.AccessLogService;
import top.yms.note.service.CryptoKeyService;
import top.yms.note.service.NoteAccessService;
import top.yms.note.service.SearchService;
import top.yms.note.util.AesUtil;
import top.yms.note.util.ReadingPasswordUtil;
import top.yms.note.util.UserContext;

import java.util.*;
import java.util.function.Consumer;

@Service
public class NoteAccessServiceImpl implements NoteAccessService {

    private final NoteMapper noteMapper;
    private final FolderMapper folderMapper;
    private final UnlockTokenMapper unlockTokenMapper;
    private final CryptoKeyService cryptoKeyService;
    private final AccessLogService accessLogService;
    private final SearchService searchService;

    @Value("${note.unlock.token-minutes:30}")
    private int tokenMinutes;

    public NoteAccessServiceImpl(NoteMapper noteMapper, FolderMapper folderMapper,
                                 UnlockTokenMapper unlockTokenMapper, CryptoKeyService cryptoKeyService,
                                 AccessLogService accessLogService, SearchService searchService) {
        this.noteMapper = noteMapper;
        this.folderMapper = folderMapper;
        this.unlockTokenMapper = unlockTokenMapper;
        this.cryptoKeyService = cryptoKeyService;
        this.accessLogService = accessLogService;
        this.searchService = searchService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void encrypt(String targetType, String targetId) {
        String userId = requireUserId();
        String type = normalizeType(targetType);
        if ("note".equals(type)) {
            NoteEntity note = ownedNote(targetId, userId);
            note.setIsLocked(1);
            noteMapper.updateById(note);
            // 直接加密已有正文和版本，但不设阅读密码（passwordHash 留空），首次解锁时设置
            cryptoKeyService.encryptNoteAndVersions(note);
            searchService.deleteNote(targetId);
        } else {
            FolderEntity folder = ownedFolder(targetId, userId);
            folder.setIsLocked(1);
            folderMapper.updateById(folder);
            searchService.reindexFolderTree(userId, targetId);
        }
        accessLogService.log("ENCRYPT", type, targetId, true, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setPassword(String targetType, String targetId, String password) {
        String userId = requireUserId();
        checkPassword(password);
        String type = normalizeType(targetType);
        if ("note".equals(type)) {
            NoteEntity note = ownedNote(targetId, userId);
            note.setPasswordHash(ReadingPasswordUtil.encode(password));
            note.setIsLocked(1);
            noteMapper.updateById(note);
            // 设置阅读密码时，把已有正文和版本一起加密，避免明文残留
            cryptoKeyService.encryptNoteAndVersions(note);
            // 加密笔记不入全文索引
            searchService.deleteNote(targetId);
        } else {
            FolderEntity folder = ownedFolder(targetId, userId);
            folder.setPasswordHash(ReadingPasswordUtil.encode(password));
            folder.setIsLocked(1);
            folderMapper.updateById(folder);
            // 目录及其所有子目录下的笔记一并从全文索引移除
            searchService.reindexFolderTree(userId, targetId);
        }
        accessLogService.log("SET_PASSWORD", type, targetId, true, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelPassword(String targetType, String targetId, String password) {
        String userId = requireUserId();
        String type = normalizeType(targetType);
        if ("note".equals(type)) {
            NoteEntity note = ownedNote(targetId, userId);
            String hash = note.getPasswordHash();
            if (hash != null && !hash.isBlank() && !ReadingPasswordUtil.matches(password, hash)) {
                accessLogService.log("CANCEL_PASSWORD", type, targetId, false, "密码错误");
                throw new BusinessException(ErrorCode.INVALID_READ_PASSWORD, "阅读密码错误");
            }
            // 先解密落库，再取消锁定，避免历史内容无法读取
            cryptoKeyService.decryptNoteAndVersions(note);
            note.setIsLocked(0);
            note.setPasswordHash(null);
            noteMapper.updateById(note);
            // 取消密码后重建索引（若仍在加密目录下，indexNote 内部会再次跳过）
            searchService.indexNote(note);
        } else {
            FolderEntity folder = ownedFolder(targetId, userId);
            String hash = folder.getPasswordHash();
            if (hash != null && !hash.isBlank() && !ReadingPasswordUtil.matches(password, hash)) {
                accessLogService.log("CANCEL_PASSWORD", type, targetId, false, "密码错误");
                throw new BusinessException(ErrorCode.INVALID_READ_PASSWORD, "阅读密码错误");
            }
            folder.setIsLocked(0);
            folder.setPasswordHash(null);
            folderMapper.updateById(folder);
            // 目录取消密码后，重建该目录及子目录的索引（仍被更上层加密目录锁住的节点会自动跳过）
            searchService.reindexFolderTree(userId, targetId);
        }
        revokeTokens(type, targetId);
        accessLogService.log("CANCEL_PASSWORD", type, targetId, true, null);
    }

    @Override
    public UnlockResultVO unlock(String targetType, String targetId, String password) {
        String userId = requireUserId();
        checkPassword(password);
        String type = normalizeType(targetType);
        String storedHash;
        if ("note".equals(type)) {
            storedHash = ownedNote(targetId, userId).getPasswordHash();
        } else {
            storedHash = ownedFolder(targetId, userId).getPasswordHash();
        }
        if (storedHash == null || storedHash.isBlank()) {
            // 直接加密后尚未设置密码：首次解锁输入的密码即为阅读密码
            String hash = ReadingPasswordUtil.encode(password);
            if ("note".equals(type)) {
                NoteEntity note = ownedNote(targetId, userId);
                note.setPasswordHash(hash);
                noteMapper.updateById(note);
            } else {
                FolderEntity folder = ownedFolder(targetId, userId);
                folder.setPasswordHash(hash);
                folderMapper.updateById(folder);
            }
            accessLogService.log("SET_PASSWORD", type, targetId, true, "首次解锁设置密码");
        } else if (!ReadingPasswordUtil.matches(password, storedHash)) {
            accessLogService.log("UNLOCK_FAIL", type, targetId, false, "密码错误");
            throw new BusinessException(ErrorCode.INVALID_READ_PASSWORD, "密码错误，请重新输入");
        }

        String rawToken = UUID.randomUUID().toString().replace("-", "");
        UnlockTokenEntity token = new UnlockTokenEntity();
        token.setId(IdWorker.getIdStr());
        token.setUserId(userId);
        token.setTargetType(type);
        token.setTargetId(targetId);
        token.setTokenHash(AesUtil.sha256Hex(rawToken));
        token.setRevoked(0);
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.MINUTE, Math.max(1, tokenMinutes));
        token.setExpiresAt(cal.getTime());
        unlockTokenMapper.insert(token);

        accessLogService.log("UNLOCK_SUCCESS", type, targetId, true, null);
        UnlockResultVO result = new UnlockResultVO();
        result.setToken(rawToken);
        result.setExpiresAt(token.getExpiresAt());
        result.setTargetType(type);
        result.setTargetId(targetId);
        return result;
    }

    @Override
    public void revokeRawTokens(List<String> rawTokens) {
        String userId = UserContext.getUserId();
        if (userId == null || userId.isBlank() || rawTokens == null || rawTokens.isEmpty()) return;
        for (String raw : rawTokens) {
            if (raw == null || raw.isBlank()) continue;
            String hash = AesUtil.sha256Hex(raw.trim());
            List<UnlockTokenEntity> tokens = unlockTokenMapper.selectList(new LambdaQueryWrapper<UnlockTokenEntity>()
                    .eq(UnlockTokenEntity::getUserId, userId)
                    .eq(UnlockTokenEntity::getTokenHash, hash)
                    .eq(UnlockTokenEntity::getRevoked, 0));
            for (UnlockTokenEntity token : tokens) {
                token.setRevoked(1);
                unlockTokenMapper.updateById(token);
            }
        }
        accessLogService.log("REVOKE_TOKEN", "access", null, true, "离开笔记或目录后撤销解锁 token");
    }

    @Override
    public void requireUnlockForNote(NoteEntity note) {
        if (note == null) return;
        String userId = note.getUserId();
        if (isLocked(note.getIsLocked()) && !hasMatchingToken("note", note.getId(), userId, note.getFolderId(), currentTokens())) {
            deny("note", note.getId(), "需要输入笔记阅读密码");
        }
        walkLockedFolders(userId, note.getFolderId(), folder -> {
            if (!hasMatchingToken("folder", folder.getId(), userId, folder.getId(), currentTokens())) {
                deny("folder", folder.getId(), "需要输入文件夹阅读密码");
            }
        });
    }

    @Override
    public void requireUnlockForFolder(String folderId) {
        if (folderId == null || folderId.isBlank() || "0".equals(folderId)) return;
        String userId = UserContext.getUserId();
        if (userId == null || userId.isBlank()) return;
        walkLockedFolders(userId, folderId, folder -> {
            if (!hasMatchingToken("folder", folder.getId(), userId, folder.getId(), currentTokens())) {
                deny("folder", folder.getId(), "需要输入文件夹阅读密码");
            }
        });
    }

    @Override
    public boolean isNoteLockedByTree(NoteEntity note) {
        if (note == null) return false;
        if (isLocked(note.getIsLocked())) return true;
        String userId = note.getUserId();
        final boolean[] locked = {false};
        walkLockedFolders(userId, note.getFolderId(), f -> locked[0] = true);
        return locked[0];
    }

    private boolean hasMatchingToken(String targetType, String targetId, String ownerUserId,
                                     String folderId, List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) return false;
        for (String raw : tokens) {
            if (raw == null || raw.isBlank()) continue;
            String hash = AesUtil.sha256Hex(raw.trim());
            UnlockTokenEntity token = unlockTokenMapper.selectOne(new LambdaQueryWrapper<UnlockTokenEntity>()
                    .eq(UnlockTokenEntity::getTokenHash, hash)
                    .eq(UnlockTokenEntity::getRevoked, 0)
                    .gt(UnlockTokenEntity::getExpiresAt, new Date()));
            if (token == null || !ownerUserId.equals(token.getUserId())) continue;
            if ("note".equals(targetType)) {
                if ("note".equals(token.getTargetType()) && targetId.equals(token.getTargetId())) return true;
                if ("folder".equals(token.getTargetType())
                        && isFolderDescendantOf(ownerUserId, folderId, token.getTargetId())) return true;
            } else if ("folder".equals(targetType)) {
                if ("folder".equals(token.getTargetType())
                        && isFolderDescendantOf(ownerUserId, targetId, token.getTargetId())) return true;
            }
        }
        return false;
    }

    private boolean isFolderDescendantOf(String userId, String childId, String ancestorId) {
        if (childId == null || ancestorId == null) return false;
        if (childId.equals(ancestorId) || "0".equals(ancestorId)) return true;
        Map<String, FolderEntity> map = folderMap(userId);
        Set<String> seen = new HashSet<>();
        String cur = childId;
        while (cur != null && !"0".equals(cur) && seen.add(cur)) {
            if (cur.equals(ancestorId)) return true;
            FolderEntity f = map.get(cur);
            cur = f == null ? null : f.getParentId();
        }
        return false;
    }

    private void walkLockedFolders(String userId, String folderId, Consumer<FolderEntity> consumer) {
        if (userId == null || folderId == null || "0".equals(folderId)) return;
        Map<String, FolderEntity> map = folderMap(userId);
        Set<String> seen = new HashSet<>();
        String cur = folderId;
        while (cur != null && !"0".equals(cur) && seen.add(cur)) {
            FolderEntity f = map.get(cur);
            if (f == null) break;
            if (isLocked(f.getIsLocked())) consumer.accept(f);
            cur = f.getParentId();
        }
    }

    private Map<String, FolderEntity> folderMap(String userId) {
        List<FolderEntity> folders = folderMapper.selectList(new LambdaQueryWrapper<FolderEntity>()
                .eq(FolderEntity::getUserId, userId));
        Map<String, FolderEntity> map = new HashMap<>();
        for (FolderEntity f : folders) map.put(f.getId(), f);
        return map;
    }

    private List<String> currentTokens() {
        List<String> tokens = new ArrayList<>();
        HttpServletRequest request = currentRequest();
        if (request == null) return tokens;
        addTokens(tokens, request.getHeader("X-Unlock-Token"));
        addTokens(tokens, request.getParameter("unlock"));
        return tokens;
    }

    private void addTokens(List<String> target, String value) {
        if (value == null || value.isBlank()) return;
        for (String s : value.split(",")) {
            if (!s.isBlank()) target.add(s.trim());
        }
    }

    private void revokeTokens(String targetType, String targetId) {
        String userId = UserContext.getUserId();
        List<UnlockTokenEntity> tokens = unlockTokenMapper.selectList(new LambdaQueryWrapper<UnlockTokenEntity>()
                .eq(UnlockTokenEntity::getUserId, userId)
                .eq(UnlockTokenEntity::getTargetType, targetType)
                .eq(UnlockTokenEntity::getTargetId, targetId)
                .eq(UnlockTokenEntity::getRevoked, 0));
        for (UnlockTokenEntity token : tokens) {
            token.setRevoked(1);
            unlockTokenMapper.updateById(token);
        }
    }

    private void deny(String targetType, String targetId, String message) {
        accessLogService.log("ACCESS_DENIED", targetType, targetId, false, message);
        throw new BusinessException(ErrorCode.NEED_UNLOCK, message);
    }

    private boolean isLocked(Integer value) {
        return value != null && value == 1;
    }

    private String normalizeType(String targetType) {
        if (!"note".equals(targetType) && !"folder".equals(targetType)) {
            throw new BusinessException("目标类型只能是 note 或 folder");
        }
        return targetType;
    }

    private void checkPassword(String password) {
        if (password == null || password.isBlank()) throw new BusinessException("阅读密码不能为空");
    }

    private String requireUserId() {
        String userId = UserContext.getUserId();
        if (userId == null || userId.isBlank()) throw new BusinessException(401, "未登录");
        return userId;
    }

    private NoteEntity ownedNote(String id, String userId) {
        NoteEntity note = noteMapper.selectById(id);
        if (note == null || !userId.equals(note.getUserId())) throw new BusinessException(404, "笔记不存在");
        return note;
    }

    private FolderEntity ownedFolder(String id, String userId) {
        FolderEntity folder = folderMapper.selectById(id);
        if (folder == null || !userId.equals(folder.getUserId())) throw new BusinessException(404, "文件夹不存在");
        return folder;
    }

    private HttpServletRequest currentRequest() {
        var attrs = RequestContextHolder.getRequestAttributes();
        return attrs instanceof ServletRequestAttributes sra ? sra.getRequest() : null;
    }
}
