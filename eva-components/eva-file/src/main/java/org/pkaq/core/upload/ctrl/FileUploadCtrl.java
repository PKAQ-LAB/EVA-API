package org.pkaq.core.upload.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.upload.condition.FileUploadCondition;
import org.pkaq.core.upload.provider.FileProvider;
import org.springframework.context.annotation.Conditional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@Tag(name = "文件上传", description = "接收临时文件并返回业务确认所需的文件标识")
@RestController
@RequiredArgsConstructor
@RequestMapping("/upload")
@Conditional(FileUploadCondition.class)
public class FileUploadCtrl {

    // 文件上传实现
    private final FileProvider fileUploadProvider;

    @Operation(summary = "上传临时文件", description = "按存储配置接收文件，将标识写入响应的 pname 字段")
    @PostMapping("/file")
    public Response<Object> upload(
            @Parameter(description = "待上传的文件") MultipartFile file,
            @Parameter(description = "业务路径提示，RustFS 使用服务端生成的对象键") String path) throws Exception {
        String filePath = fileUploadProvider.upload(file, path);
        return Response.success(Map.of("pname", filePath));
    }
}
