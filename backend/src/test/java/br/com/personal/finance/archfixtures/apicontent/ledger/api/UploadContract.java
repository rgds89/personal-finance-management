package br.com.personal.finance.archfixtures.apicontent.ledger.api;

import org.springframework.web.multipart.MultipartFile;

public record UploadContract(MultipartFile file) {
}
