#!/usr/bin/env python3
"""Local OpenAI-compatible mock used to test LiteChat without a real key.

It supports:
  * deepseek-chat / deepseek-reasoner streams
  * deepseek-flash + deepseek_web_search server tools, citations and search events
  * Files API uploads and chat requests containing file/image blocks
"""
import json
import re
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

LOG_FILE = Path(__file__).resolve().parent / "requests.log"

REASONING = (
    "用户想要一个杭州周末两日游，预算 1500 元以内，偏好自然风光和本地美食。"
    "我需要把行程安排得松弛一些，避免景点堆砌。第一天可以围绕西湖西线和灵隐寺，"
    "第二天去小河直街和运河一带。住宿控制在 500 元左右，餐饮以本地小吃为主。"
    "交通尽量地铁和公交。最后给出预算表和可执行的时间表。"
)

CONTENT = """# 杭州周末两日游

杭州适合慢慢逛。下面这份行程控制在 **1500 元以内**，兼顾自然风光和本地美食，也不会太赶。

## 第一天：西湖西线 + 灵隐

- **08:30** 抵达西湖，从断桥残雪开始沿白堤散步
- **10:30** 骑行到曲院风荷，找一处湖边茶馆休息
- **12:00** 午餐：知味观（人均约 45 元），试试片儿川和小笼
- **14:00** 灵隐寺与飞来峰（门票合计约 75 元）
- **18:30** 晚餐去河坊街，推荐葱包桧和定胜糕

## 第二天：运河 + 小河直街

- **09:30** 小河直街闲逛，拍老房子和运河驳岸
- **11:30** 拱宸桥附近吃一碗片儿川
- **14:00** 中国京杭大运河博物馆（免费）
- **16:30** 城市阳台看钱塘江日落
- **18:00** 返程

## 预算参考

| 项目 | 预算 |
| --- | --- |
| 住宿（1 晚） | 500 元 |
| 餐饮 | 300 元 |
| 门票 | 150 元 |
| 市内交通 | 100 元 |
| 其他 | 150 元 |
| **合计** | **1200 元** |

> 小提示：周末西湖周边人多，建议地铁出行，并用 `杭州地铁` App 查看实时线路。

```python
spots = ["断桥", "曲院风荷", "灵隐寺", "小河直街"]
for spot in spots:
    print(f"下一站：{spot}")
```

祝你玩得开心！[查看更多杭州攻略](https://www.gotrip.hk/hangzhou/)"""

SEARCH_REASONING = (
    "用户的问题具有时效性，需要联网确认。"
    "我先搜索相关信息，再根据来源整理成可执行的建议。"
)

SEARCH_CONTENT = """# 联网搜索示例

我已收到搜索请求。这是 LiteChat 本地 mock 返回的演示结果。

## 可以这样安排

- **第一天**：城市漫步，避开中午人流高峰
- **第二天**：博物馆和本地餐饮
- 出发前确认预约、天气和交通信息

> 这个回答只用于测试界面和协议，不是真实搜索结果。

以上信息来自公开网络，出行前建议查看官方最新通知。"""

SEARCH_SOURCES = [
    {
        "type": "url",
        "url": "https://example.com/demo-weather",
        "title": "示例来源：周末天气",
        "snippet": "这是一个本地 mock 生成的示例搜索结果。",
        "site_name": "Example Weather",
    },
    {
        "type": "url",
        "url": "https://example.com/demo-events",
        "title": "示例来源：周末活动",
        "snippet": "这是一个本地 mock 生成的示例搜索结果。",
        "site_name": "Example Events",
    },
]

ATTACHMENT_CONTENT = """# 附件已收到

这是 LiteChat 本地 mock 对附件的演示回复。真实应用会把图片或文档上传到
DeepSeek Files API，然后把 `file_id` 放进 Chat Completions 的 `file` 内容块。

- 已收到图片或文件附件
- 可以基于图片、PDF、Word、PPT、文本或表格继续提问
- 真实内容理解需要连接真实 DeepSeek API Key

如果你在真实 API 下看到这段文字，说明连接到了本地 mock，而不是官方服务。
"""


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        line = "%s - %s\n" % (self.log_date_time_string(), fmt % args)
        with open(LOG_FILE, "a", encoding="utf-8") as fh:
            fh.write(line)

    def do_GET(self):
        if self.path.rstrip("/") == "/models":
            auth = self.headers.get("Authorization", "")
            if "bad" in auth:
                self._json(401, {"error": {"message": "Authentication Fails (invalid key)"}})
                return
            self._json(200, {"object": "list", "data": [
                {"id": "deepseek-chat"},
                {"id": "deepseek-reasoner"},
                {"id": "deepseek-flash"},
            ]})
            return
        self._json(404, {"error": {"message": "not found"}})

    def do_POST(self):
        path = self.path.rstrip("/")
        if path == "/files":
            self._handle_file_upload()
            return
        if path != "/chat/completions":
            self._json(404, {"error": {"message": "not found"}})
            return
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length)
        try:
            request = json.loads(raw.decode("utf-8"))
        except Exception:
            request = {}
        with open(LOG_FILE, "a", encoding="utf-8") as fh:
            fh.write("REQUEST %s\n" % json.dumps(request, ensure_ascii=False)[:6000])
        auth = self.headers.get("Authorization", "")
        if "bad" in auth:
            self._json(401, {"error": {"message": "Authentication Fails (invalid key)"}})
            return

        model = request.get("model", "deepseek-chat")
        tools = request.get("tools") or []
        search_enabled = any(t.get("type") == "deepseek_web_search" for t in tools)
        thinking = (request.get("thinking") or {}).get("type") == "enabled"
        has_files = self._has_files(request.get("messages") or [])

        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream; charset=utf-8")
        self.send_header("Cache-Control", "no-cache")
        self.send_header("Connection", "keep-alive")
        self.end_headers()
        try:
            if has_files:
                self._stream_text(model, ATTACHMENT_CONTENT, thinking)
            elif model == "deepseek-flash" and search_enabled:
                self._stream_search(model, thinking)
            elif model == "deepseek-reasoner":
                for piece in chunks(REASONING, 14):
                    self._chunk({"reasoning_content": piece}, model)
                    time.sleep(0.035)
                time.sleep(0.2)
                for piece in chunks(CONTENT, 10):
                    self._chunk({"content": piece}, model)
                    time.sleep(0.028)
                self._chunk({}, model, finish="stop", usage=self._usage())
            else:
                for piece in chunks(CONTENT, 10):
                    self._chunk({"content": piece}, model)
                    time.sleep(0.028)
                self._chunk({}, model, finish="stop", usage=self._usage())
            self.wfile.write(b"data: [DONE]\n\n")
            self.wfile.flush()
        except (BrokenPipeError, ConnectionResetError):
            pass

    def _handle_file_upload(self):
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length)
        text = raw.decode("utf-8", "replace")
        purpose = "user_data"
        match = re.search(r'name="purpose"\r\n\r\n([^\r\n]+)', text)
        if match:
            purpose = match.group(1).strip()
        filename = "attachment"
        match = re.search(r'filename="([^"]+)"', text)
        if match:
            filename = match.group(1)
        file_id = "file-api-mock-" + uuid.uuid4().hex[:16]
        with open(LOG_FILE, "a", encoding="utf-8") as fh:
            fh.write("UPLOAD filename=%s purpose=%s bytes=%s id=%s\n"
                     % (filename, purpose, length, file_id))
        body = json.dumps({
            "id": file_id,
            "object": "file",
            "bytes": length,
            "created_at": int(time.time()),
            "filename": filename,
            "purpose": purpose,
        }, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    @staticmethod
    def _has_files(messages):
        for message in messages:
            content = message.get("content")
            if isinstance(content, list):
                for block in content:
                    if isinstance(block, dict) and block.get("type") == "file":
                        return True
        return False

    def _stream_text(self, model, text, thinking):
        if thinking:
            for piece in chunks("已收到附件，我正在读取其中的内容并整理回复。", 12):
                self._chunk({"reasoning_content": piece}, model)
                time.sleep(0.035)
        time.sleep(0.4)
        for piece in chunks(text, 10):
            self._chunk({"content": piece}, model)
            time.sleep(0.025)
        self._chunk({}, model, finish="stop", usage=self._usage())

    def _stream_search(self, model, thinking):
        if thinking:
            for piece in chunks(SEARCH_REASONING, 12):
                self._chunk({"reasoning_content": piece}, model)
                time.sleep(0.035)
        self._tool_event("call_started", step=0, call={
            "index": 0,
            "id": "srvtoolu_s_mock_1",
            "type": "deepseek_web_search",
            "kind": "search",
            "action": {"type": "search", "queries": ["杭州 周末 天气", "杭州 周末 活动"]},
        }, model=model)
        time.sleep(0.8)
        self._tool_event("call_completed", step=0, call={
            "index": 0,
            "id": "srvtoolu_s_mock_1",
            "type": "deepseek_web_search",
            "kind": "search",
            "action": {"type": "search", "queries": ["杭州 周末 天气", "杭州 周末 活动"]},
            "status": "completed",
            "sources": SEARCH_SOURCES,
        }, model=model)
        time.sleep(0.25)
        for piece in chunks(SEARCH_CONTENT, 10):
            self._chunk({"content": piece}, model)
            time.sleep(0.03)
        server_calls = [{
            "index": 0,
            "reasoning_content": SEARCH_REASONING if thinking else "",
            "calls": [{
                "index": 0,
                "id": "srvtoolu_s_mock_1",
                "type": "deepseek_web_search",
                "kind": "search",
                "action": {"type": "search", "queries": ["杭州 周末 天气", "杭州 周末 活动"]},
                "status": "completed",
                "sources": SEARCH_SOURCES,
            }],
        }]
        annotations = [
            {"type": "url_citation", "url_citation": {
                "url": "https://example.com/demo-weather",
                "title": "示例来源：周末天气",
                "start_index": 0,
                "end_index": 18,
            }},
        ]
        self._chunk({"server_tool_calls": server_calls, "annotations": annotations},
                    model, finish="stop", usage=self._usage())

    def _tool_event(self, event_type, step, call, model):
        obj = {
            "id": "chatcmpl-mock",
            "object": "chat.completion.chunk",
            "created": int(time.time()),
            "model": model,
            "choices": [{
                "index": 0,
                "delta": {},
                "finish_reason": None,
                "server_tool_event": {
                    "type": event_type,
                    "step": step,
                    "call": call,
                },
            }],
        }
        self.wfile.write(("data: " + json.dumps(obj, ensure_ascii=False) + "\n\n").encode("utf-8"))
        self.wfile.flush()

    def _chunk(self, delta, model, finish=None, usage=None):
        obj = {
            "id": "chatcmpl-mock",
            "object": "chat.completion.chunk",
            "created": int(time.time()),
            "model": model,
            "choices": [{"index": 0, "delta": delta, "finish_reason": finish}],
        }
        if usage:
            obj["usage"] = usage
        data = "data: " + json.dumps(obj, ensure_ascii=False) + "\n\n"
        self.wfile.write(data.encode("utf-8"))
        self.wfile.flush()

    def _usage(self):
        return {
            "prompt_tokens": 120,
            "completion_tokens": 412,
            "total_tokens": 532,
            "prompt_cache_hit_tokens": 64,
            "prompt_cache_miss_tokens": 56,
        }

    def _json(self, code, obj):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


def chunks(text, size):
    for i in range(0, len(text), size):
        yield text[i:i + size]


if __name__ == "__main__":
    print("LiteChat mock API on http://127.0.0.1:8787", flush=True)
    ThreadingHTTPServer(("127.0.0.1", 8787), Handler).serve_forever()
