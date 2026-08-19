# BÀI 5: Gỡ Lỗi Lập Trình Phòng Thủ – Self-Invocation & Trôi Ngữ Cảnh Security

> Phân tích chi tiết nguyên nhân lỗi và bằng chứng chạy thực tế.
> Mã nguồn refactor nằm trực tiếp trong `src`:
> - `com.rik.rikkeipay.audit.AuditLogService` — service @Async tách riêng
> - `com.rik.rikkeipay.audit.BankTransactionService` — service chính, gọi qua bean
> - `com.rik.rikkeipay.config.AsyncSecurityConfig` — Thread Pool + DelegatingSecurityContextAsyncTaskExecutor
> - Test: `com.rik.rikkeipay.AsyncAuditSecurityTest`

---

## 1. Nguyên nhân gốc rễ Lỗi 1: Self-Invocation → @Async bị bỏ qua → chạy đồng bộ (block 2 giây)

`@Async` được Spring triển khai bằng **Spring AOP Proxy**:

```
                     ┌────────────────────────────────────────────┐
 Client ───────────► │            SPRING PROXY (bean)             │
                     │  call QUA proxy  → @Async được intercept   │
                     │  call NỘI BỘ (this.x) → KHÔNG qua proxy    │
                     └────────────────────────────────────────────┘
                                   ▲                    │
                                   │ this.writeAuditLog │ (nội bộ cùng đối tượng)
                     ┌─────────────┴─────────────┐      ▼
                     │  BankTransactionService    │   writeAuditLog()  ← chạy ĐỒNG BỘ
                     │  (target object, không AOP)│
                     └───────────────────────────┘
```

**Mã gốc lỗi:**
```java
this.writeAuditLog(toAccount, amount);   // self-invocation
```

**Giải thích:**
- Bean Spring quản lý là **proxy**, còn `this` bên trong method là **target object** (đối tượng thật, không có AOP).
- `this.writeAuditLog(...)` là lời gọi **nội bộ trong cùng đối tượng** → đi thẳng vào target, **không đi qua proxy** → bộ interceptor của `@Async` không bao giờ chạy.
- Kết quả: `writeAuditLog` thực thi **đồng bộ trên luồng API**, `Thread.sleep(2000)` chặn luồng khách hàng 2 giây → API nghẽn.

**Dấu hiệu nhận biết:** in `Thread.currentThread().getName()` — mã gốc ra tên luồng API (`http-nio-8080-exec-*`) thay vì tên luồng pool (`audit-async-*`).

---

## 2. Nguyên nhân gốc rễ Lỗi 2: Trôi ngữ cảnh Thread → SecurityContextHolder null → NullPointerException

`SecurityContextHolder` mặc định dùng **ThreadLocal** (chiến lược `MODE_THREADLOCAL`):

```
Thread A (request API, ĐÃ xác thực)          Thread B (pool thread, MỚI tạo)
┌──────────────────────────────┐              ┌──────────────────────────────┐
│ SecurityContextHolder        │              │ SecurityContextHolder        │
│   └─ ThreadLocal(A)          │              │   └─ ThreadLocal(B) = RỖNG    │
│      = { user: customer001 } │              │      → getAuthentication()   │
│                              │  SUBMIT      │        = null → .getName()   │
│   submit async task ─────────┼────────────► │        = NullPointerException│
└──────────────────────────────┘              └──────────────────────────────┘
```

**Giải thích:**
- Mỗi luồng có `ThreadLocal` riêng. Thread B do pool tạo ra có `SecurityContextHolder` **trống**, không kế thừa context của thread A.
- Trên luồng B: `SecurityContextHolder.getContext().getAuthentication()` = `null` → `.getName()` ném **NullPointerException**.

---

## 3. Cách khắc phục

### 3.1. Sửa Lỗi 1 — Tách service + gọi qua bean (proxy)

- Tách method ghi audit sang class riêng `AuditLogService` (bean riêng, có proxy `@Async`).
- `BankTransactionService` **tiêm** `AuditLogService` và gọi `auditLogService.writeAuditLog(...)` → lời gọi đi **qua proxy** → `@Async` được áp dụng → chạy bất đồng bộ, API không block.

### 3.2. Sửa Lỗi 2 — Bọc Thread Pool bằng `DelegatingSecurityContextAsyncTaskExecutor`

- Cấu hình Thread Pool `ThreadPoolTaskExecutor` (core=2, max=4, queue=100, prefix `audit-async-`).
- Bọc pool bằng `DelegatingSecurityContextAsyncTaskExecutor` — với mỗi task:
  1. **chụp** `SecurityContext` của luồng gửi (luồng API đã xác thực),
  2. **cài** vào luồng worker trước khi chạy,
  3. **dọn dẹp** sau khi xong → không rò rỉ context giữa các task.
- `@EnableAsync` + `AsyncConfigurer.getAsyncExecutor()` đăng ký executor làm mặc định; `@Async("auditTaskExecutor")` gắn tường minh theo tên bean.

---

## 4. Bằng chứng chạy thực tế

Chạy: `gradlew test --tests com.rik.rikkeipay.AsyncAuditSecurityTest` — **PASSED**, build thành công.

Log console thực tế:

```
INFO c.rik.rikkeipay.audit.AuditLogService : Audit log: transaction initiated by user customer001 on thread audit-async-1
INFO c.rik.rikkeipay.audit.AuditLogService : Audit log successfully written to database for transaction to 12345678901234567890
AsyncAuditSecurityTest > auditIsAsyncAndSecurityContextIsPropagated() PASSED
BUILD SUCCESSFUL
```

**Kiểm chứng trong test** (`AsyncAuditSecurityTest`):
1. **Không block API:** `assertThat(elapsedMs).isLessThan(1500)` — `executeTransfer` trả về trong <1.5s dù audit ngủ 2s → chứng minh `@Async` thực sự chạy (mã gốc block ~2000ms).
2. **Chạy trên thread pool:** log hiển thị `thread audit-async-1` (không phải thread API).
3. **SecurityContext được truyền:** log hiển thị `user customer001` → `getAuthentication()` không null trên luồng worker → hết NullPointerException.

**Lưu ý chạy lại:** cần thiết lập xác thực giả trước khi gọi:
```java
SecurityContext ctx = SecurityContextHolder.createEmptyContext();
ctx.setAuthentication(new UsernamePasswordAuthenticationToken("customer001", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
SecurityContextHolder.setContext(ctx);
```

---

## 5. Tóm tắt

| Lỗi | Nguyên nhân | Giải pháp | Kết quả |
|---|---|---|---|
| API block 2s | Self-invocation `this.writeAuditLog()` không qua AOP proxy → @Async bị bỏ qua | Tách `AuditLogService` thành bean riêng, gọi qua bean tiêm | `elapsedMs < 1500` → bất đồng bộ |
| NullPointerException | Thread pool có `SecurityContextHolder` (ThreadLocal) rỗng | `DelegatingSecurityContextAsyncTaskExecutor` truyền context từ luồng gửi sang luồng worker | Đọc được `user=customer001`, hết NPE |