package top.yms.note.service;

import top.yms.note.dto.CryptoKeyDTO;
import top.yms.note.entity.NoteEntity;
import top.yms.note.entity.NoteVersionEntity;

public interface CryptoKeyService {
    boolean hasKey();

    String currentKey();

    void setOrRotate(CryptoKeyDTO req);

    void encryptFields(NoteEntity note);

    void decryptFields(NoteEntity note);

    void encryptNoteAndVersions(NoteEntity note);

    void decryptNoteAndVersions(NoteEntity note);

    void decryptVersion(NoteVersionEntity version);
}
