package top.yms.note;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("top.yms.note.mapper")
public class MingyangNoteApplication {
    public static void main(String[] args) {
        SpringApplication.run(MingyangNoteApplication.class, args);
    }
}
