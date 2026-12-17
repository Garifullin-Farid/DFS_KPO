package ru.dfs.coordinator.file;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ru.dfs.coordinator.security.AuthUser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "Файлы")
@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileService fileService;

    public FileController(FileService fileService) {
        this.fileService = fileService;
    }

    @Operation(summary = "Загрузить файл: он делится на фрагменты и раскладывается по узлам хранения")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FileResponse upload(@RequestPart("file") MultipartFile file,
                               @Parameter(hidden = true) @AuthenticationPrincipal AuthUser user) {
        return fileService.upload(user.id(), file);
    }

    @Operation(summary = "Список файлов пользователя; параметр query ищет по части имени")
    @GetMapping
    public List<FileResponse> list(@RequestParam(required = false) String query,
                                   @Parameter(hidden = true) @AuthenticationPrincipal AuthUser user) {
        return fileService.list(user.id(), query);
    }

    @Operation(summary = "Сведения о файле: фрагменты и узлы, на которых они лежат")
    @GetMapping("/{id}")
    public FileDetailsResponse details(@PathVariable long id,
                                       @Parameter(hidden = true) @AuthenticationPrincipal AuthUser user) {
        return fileService.details(user.id(), id);
    }

    @Operation(summary = "Скачать файл: фрагменты собираются с узлов, проверяется контрольная сумма")
    @GetMapping("/{id}/download")
    public void download(@PathVariable long id,
                         @Parameter(hidden = true) @AuthenticationPrincipal AuthUser user,
                         HttpServletResponse response) throws IOException {
        FileService.DownloadPlan plan = fileService.prepareDownload(user.id(), id);
        response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        response.setContentLengthLong(plan.size());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(plan.name(), StandardCharsets.UTF_8).build().toString());
        fileService.writeTo(plan, response.getOutputStream());
    }

    @Operation(summary = "Удалить файл вместе с фрагментами на узлах")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id, @Parameter(hidden = true) @AuthenticationPrincipal AuthUser user) {
        fileService.delete(user.id(), id);
    }
}
