package kg.tickets.service;

import kg.tickets.dto.TicketFile;
import kg.tickets.exception.ApiException;
import kg.tickets.model.Listing;
import kg.tickets.model.ListingStatus;
import kg.tickets.repository.ListingRepository;
import kg.tickets.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Файл билета: загрузить может продавец, скачать только продавец и покупатель.
 * Файл хранится в базе данных (колонка file_data), а не на диске:
 * диск облачного сервера (Render) стирается при каждом перезапуске.
 */
@Service
public class FileService {
    private static final int MAX_BYTES = 5 * 1024 * 1024;

    private final ListingRepository listings;
    private final OrderRepository orders;
    private final ListingService listingService;
    /** Папка, где лежали файлы до переноса в базу. Нужна только для старых объявлений. */
    private final Path oldDir;

    public FileService(ListingRepository listings, OrderRepository orders, ListingService listingService,
                       @Value("${app.upload-dir:uploads}") String uploadDir) {
        this.listings = listings;
        this.orders = orders;
        this.listingService = listingService;
        this.oldDir = Path.of(uploadDir);
    }

    public void upload(long userId, long id, InputStream body) throws IOException {
        listings.findById(id)
                .filter(l -> l.sellerId() == userId)
                .filter(l -> l.status() == ListingStatus.DRAFT || l.status() == ListingStatus.ACTIVE)
                .orElseThrow(() -> listingService.notEditable(id, userId));

        byte[] data = body.readNBytes(MAX_BYTES + 1);
        if (data.length == 0) throw new ApiException(400, "Файл пустой");
        if (data.length > MAX_BYTES) throw new ApiException(413, "Файл больше 5 МБ");
        String ext = extension(data);                       // тип определяем по содержимому, а не по имени
        String hash = PasswordHasher.sha256(data);          // "отпечаток" файла
        if (listings.fileUsedElsewhere(hash, id))
            throw new ApiException(409, "Этот файл билета уже выставлен на продажу");

        String name = UUID.randomUUID() + "." + ext;        // имя придумываем сами
        try {
            if (listings.attachFile(id, userId, name, hash, data) == 0) throw listingService.notEditable(id, userId);
        } catch (DuplicateKeyException e) {
            throw new ApiException(409, "Этот файл билета уже выставлен на продажу");
        }
    }

    public TicketFile download(long userId, long id) throws IOException {
        Listing l = listings.findById(id)
                .filter(x -> x.fileName() != null)
                .filter(x -> x.sellerId() == userId || orders.isBuyer(id, userId))
                .orElseThrow(() -> new ApiException(404, "Файл недоступен"));

        String name = l.fileName();
        byte[] data = listings.fileData(id);
        if (data == null) {                                 // объявление, загруженное до переноса файлов в базу
            Path old = oldDir.resolve(name);
            if (!Files.exists(old)) throw new ApiException(404, "Файл недоступен");
            data = Files.readAllBytes(old);
        }
        String type = name.endsWith(".pdf") ? "application/pdf" : name.endsWith(".png") ? "image/png" : "image/jpeg";
        return new TicketFile(data, type, "ticket-" + id + name.substring(name.lastIndexOf('.')));
    }

    private static String extension(byte[] d) {
        if (starts(d, 0x25, 0x50, 0x44, 0x46)) return "pdf";
        if (starts(d, 0x89, 0x50, 0x4E, 0x47)) return "png";
        if (starts(d, 0xFF, 0xD8, 0xFF)) return "jpg";
        throw new ApiException(400, "Нужен файл PDF, PNG или JPG");
    }

    private static boolean starts(byte[] d, int... sign) {
        if (d.length < sign.length) return false;
        for (int i = 0; i < sign.length; i++)
            if ((d[i] & 0xFF) != sign[i]) return false;
        return true;
    }
}
