# Phân tích kỹ thuật: Cơ chế Drop Span và cấu hình Non-blocking trong OpenTelemetry Batch Span Processor

## 1. Vấn đề của Hệ thống Giao dịch Ngân hàng
Trong hệ thống RikkeiPay Assistant xử lý hàng chục nghìn giao dịch mỗi ngày, hiệu năng và độ ổn định là yếu tố sống còn. Mỗi luồng (thread) xử lý giao dịch ngân hàng đều vô cùng quý giá.
Nếu sử dụng cơ chế giám sát (tracing) đồng bộ (synchronous / blocking), khi server Langfuse hoặc đường truyền mạng gặp sự cố (độ trễ cao, timeout, sập nguồn), ứng dụng Spring Boot chính sẽ bị nghẽn (block). Các luồng bị treo chờ đợi phản hồi từ hệ thống tracing sẽ dẫn đến cạn kiệt Thread Pool, từ đó khiến toàn bộ hệ thống không thể tiếp nhận thêm giao dịch mới, gây ra downtime nghiêm trọng (Cascading Failure).

## 2. Cơ chế Non-blocking thông qua Batch Span Processor
Để giải quyết vấn đề trên, OpenTelemetry cung cấp **BatchSpanProcessor**. Thay vì gửi trực tiếp từng span (đơn vị theo dõi) ngay khi giao dịch diễn ra, BatchSpanProcessor sẽ hoạt động bất đồng bộ:
- Đẩy các span vào một hàng đợi (Queue) nằm trên RAM (in-memory queue).
- Luồng chính xử lý giao dịch ngay lập tức quay lại làm việc khác (trả về response cho người dùng) mà không phải chờ đợi I/O mạng.
- Một luồng chạy ngầm (background worker thread) sẽ gom (batching) các span từ hàng đợi và gửi đi theo các khoảng thời gian (schedule-delay) hoặc khi đạt đủ số lượng (max-export-batch-size).

Điều này hoàn toàn cô lập (isolate) rủi ro sập hệ thống tracing khỏi hệ thống chính.

## 3. Cơ chế phòng thủ Drop Span khi hàng đợi đầy
Dù dùng hàng đợi trên RAM, nhưng nếu hệ thống giám sát Langfuse bị sập trong thời gian dài trong khi lưu lượng giao dịch của hệ thống đổ về quá lớn, hàng đợi sẽ bị đầy. 
Khi số lượng span trong hàng đợi chạm mốc max-queue-size (ví dụ: 2048), Batch Span Processor kích hoạt cơ chế phòng thủ **Drop Span** (từ chối/vứt bỏ span mới):
- Các span mới được sinh ra sẽ tự động bị bỏ qua và không được thêm vào hàng đợi.
- Việc "hy sinh" dữ liệu giám sát (loss of observability data) là hoàn toàn chấp nhận được trong kịch bản này để **đảm bảo sự sống còn của hệ thống nghiệp vụ lõi**. Tránh tình trạng lỗi OutOfMemoryError (OOM) hoặc ứng dụng bị treo do không thể ghi thêm span.
- Cấu hình export-timeout sẽ đóng vai trò hủy bỏ nhanh các request gửi batch bị treo quá lâu, nhanh chóng giải phóng kết nối thay vì giữ luồng ngầm mãi mãi.

## Tóm lược
Việc cấu hình Batch Span Processor với giới hạn kích thước hàng đợi và cơ chế rớt span (Drop Span) là **Bắt Buộc**. Nó tuân thủ nguyên tắc "Fail-Safe" - hệ thống phụ trợ (Tracing) có thể lỗi, nhưng hệ thống lõi (Core Banking Transaction) tuyệt đối không được gián đoạn.
