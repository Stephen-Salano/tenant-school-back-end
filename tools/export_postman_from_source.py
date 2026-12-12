#!/usr/bin/env python3
import json
import re
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parent.parent
SRC_ROOT = PROJECT_ROOT / "src" / "main" / "java" / "io" / "psyllabus" / "platform"
OUTPUT_DIR = PROJECT_ROOT / "postman" / "generated"
# Discover recursively so nested features (e.g. tenant/secret/controller) are included.
CONTROLLER_DIRS = sorted(p for p in SRC_ROOT.rglob("*Controller.java") if p.parent.name == "controller")
DTO_FILES = sorted(p for p in SRC_ROOT.rglob("*.java") if "dto" in p.relative_to(SRC_ROOT).parts[:-1])
ENUM_FILES = sorted(p for p in SRC_ROOT.rglob("*.java") if p.parent.name == "enums")

HTTP_METHODS = {
    "GetMapping": "GET",
    "PostMapping": "POST",
    "PutMapping": "PUT",
    "PatchMapping": "PATCH",
    "DeleteMapping": "DELETE",
}
PUBLIC_ENDPOINTS = {
    ("POST", "/api/auth/login"),
    ("POST", "/api/auth/refresh"),
    ("POST", "/api/auth/logout"),
    ("POST", "/api/auth/reset-required"),
}
IGNORED_PARAM_TYPES = {
    "Authentication",
    "Pageable",
    "HttpServletResponse",
    "HttpServletRequest",
    "Principal",
    "User",
}
SAMPLE_UUID = "11111111-1111-1111-1111-111111111111"
SAMPLE_DATE = "2026-01-15"
SAMPLE_DATETIME = "2026-01-15T09:00:00Z"


def strip_comments(text: str) -> str:
    result = []
    i = 0
    in_string = False
    in_char = False
    while i < len(text):
        ch = text[i]
        nxt = text[i + 1] if i + 1 < len(text) else ""

        if not in_string and not in_char and ch == "/" and nxt == "/":
            while i < len(text) and text[i] != "\n":
                i += 1
            continue

        if not in_string and not in_char and ch == "/" and nxt == "*":
            i += 2
            while i + 1 < len(text) and not (text[i] == "*" and text[i + 1] == "/"):
                i += 1
            i += 2
            continue

        result.append(ch)

        if ch == '"' and not in_char and (i == 0 or text[i - 1] != "\\"):
            in_string = not in_string
        elif ch == "'" and not in_string and (i == 0 or text[i - 1] != "\\"):
            in_char = not in_char

        i += 1

    return "".join(result)


def split_top_level(text: str, delimiter: str = ",") -> list[str]:
    parts = []
    current = []
    round_depth = angle_depth = square_depth = brace_depth = 0
    in_string = False
    quote_char = ""

    for ch in text:
        if in_string:
            current.append(ch)
            if ch == quote_char and (len(current) < 2 or current[-2] != "\\"):
                in_string = False
            continue

        if ch in {"'", '"'}:
            in_string = True
            quote_char = ch
            current.append(ch)
            continue

        if ch == "(":
            round_depth += 1
        elif ch == ")":
            round_depth -= 1
        elif ch == "<":
            angle_depth += 1
        elif ch == ">":
            angle_depth -= 1
        elif ch == "[":
            square_depth += 1
        elif ch == "]":
            square_depth -= 1
        elif ch == "{":
            brace_depth += 1
        elif ch == "}":
            brace_depth -= 1

        if (
            ch == delimiter
            and round_depth == 0
            and angle_depth == 0
            and square_depth == 0
            and brace_depth == 0
        ):
            part = "".join(current).strip()
            if part:
                parts.append(part)
            current = []
        else:
            current.append(ch)

    tail = "".join(current).strip()
    if tail:
        parts.append(tail)
    return parts


def find_matching(text: str, start: int, opener: str = "(", closer: str = ")") -> int:
    depth = 0
    in_string = False
    quote_char = ""
    i = start
    while i < len(text):
        ch = text[i]
        if in_string:
            if ch == quote_char and text[i - 1] != "\\":
                in_string = False
            i += 1
            continue

        if ch in {"'", '"'}:
            in_string = True
            quote_char = ch
            i += 1
            continue

        if ch == opener:
            depth += 1
        elif ch == closer:
            depth -= 1
            if depth == 0:
                return i
        i += 1
    raise ValueError(f"Could not match {opener}{closer} pair")


def extract_annotation_text(block: str, name: str) -> str | None:
    needle = f"@{name}"
    start = block.find(needle)
    if start < 0:
        return None
    open_idx = block.find("(", start)
    next_line = block.find("\n", start)
    if open_idx < 0 or (next_line >= 0 and next_line < open_idx):
        return needle
    close_idx = find_matching(block, open_idx)
    return block[start : close_idx + 1]


def parse_annotation_args(annotation_text: str | None) -> dict:
    if not annotation_text or "(" not in annotation_text:
        return {"positional": [], "named": {}}

    open_idx = annotation_text.find("(")
    close_idx = annotation_text.rfind(")")
    args = annotation_text[open_idx + 1 : close_idx].strip()
    if not args:
        return {"positional": [], "named": {}}

    positional = []
    named = {}
    for part in split_top_level(args):
        if "=" in part:
            key, value = part.split("=", 1)
            named[key.strip()] = value.strip()
        else:
            positional.append(part.strip())
    return {"positional": positional, "named": named}


def unquote(value: str | None) -> str | None:
    if value is None:
        return None
    value = value.strip()
    if value.startswith('"') and value.endswith('"'):
        return value[1:-1]
    return value


def parse_imports(text: str) -> dict[str, str]:
    imports = {}
    for match in re.finditer(r"import\s+([a-zA-Z0-9_.]+);", text):
        fqcn = match.group(1)
        imports[fqcn.split(".")[-1]] = fqcn
    return imports


def strip_annotations(text: str) -> str:
    result = []
    i = 0
    while i < len(text):
        if text[i] == "@":
            i += 1
            while i < len(text) and (text[i].isalnum() or text[i] in {"_", "."}):
                i += 1
            while i < len(text) and text[i].isspace():
                i += 1
            if i < len(text) and text[i] == "(":
                i = find_matching(text, i) + 1
            while i < len(text) and text[i].isspace():
                i += 1
            continue
        result.append(text[i])
        i += 1
    return "".join(result)


def normalize_type(raw_type: str) -> str:
    cleaned = strip_annotations(raw_type)
    cleaned = re.sub(r"\bfinal\b\s*", "", cleaned)
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    return cleaned


def titleize_feature(feature: str) -> str:
    return " ".join(part.capitalize() for part in feature.replace("-", " ").split())


def parse_enum_values(path: Path) -> tuple[str, list[str]] | None:
    text = strip_comments(path.read_text())
    match = re.search(r"public\s+enum\s+(\w+)\s*\{(.*)", text, re.S)
    if not match:
        return None
    name = match.group(1)
    body = match.group(2)
    enum_body = body.split(";", 1)[0].rsplit("}", 1)[0]
    constants = []
    for part in split_top_level(enum_body):
        part = part.strip()
        if not part:
            continue
        part = part.split("(", 1)[0].strip()
        if re.fullmatch(r"[A-Z0-9_]+", part):
            constants.append(part)
    return name, constants


def parse_record_components(record_body: str) -> list[dict]:
    components = []
    for part in split_top_level(record_body):
        token = re.sub(r"\s+", " ", strip_annotations(part.strip()))
        if not token:
            continue
        type_name, field_name = token.rsplit(" ", 1)
        components.append({
            "name": field_name.strip(),
            "type": normalize_type(type_name),
        })
    return components


def parse_class_fields(class_body: str) -> list[dict]:
    fields = []
    for match in re.finditer(
        r"(?:private|public|protected)\s+(?:final\s+)?([A-Za-z0-9_<>\[\], ?.]+)\s+(\w+)\s*;",
        class_body,
    ):
        fields.append({
            "name": match.group(2),
            "type": normalize_type(match.group(1)),
        })
    return fields


def parse_dto_file(path: Path) -> list[dict]:
    raw = path.read_text()
    text = strip_comments(raw)
    package_match = re.search(r"package\s+([a-zA-Z0-9_.]+);", text)
    if not package_match:
        return []

    fq_package = package_match.group(1)
    imports = parse_imports(raw)
    entries = []

    for record_match in re.finditer(r"public\s+record\s+(\w+)\s*\(", text):
        name = record_match.group(1)
        open_idx = text.find("(", record_match.start())
        close_idx = find_matching(text, open_idx)
        components = parse_record_components(text[open_idx + 1 : close_idx])
        entries.append({
            "name": name,
            "fqcn": f"{fq_package}.{name}",
            "package": fq_package,
            "kind": "record",
            "fields": components,
            "imports": imports,
            "path": str(path.relative_to(PROJECT_ROOT)),
        })

    class_match = re.search(r"public\s+class\s+(\w+)\s*\{", text)
    if class_match:
        name = class_match.group(1)
        open_idx = text.find("{", class_match.start())
        close_idx = text.rfind("}")
        fields = parse_class_fields(text[open_idx + 1 : close_idx])
        entries.append({
            "name": name,
            "fqcn": f"{fq_package}.{name}",
            "package": fq_package,
            "kind": "class",
            "fields": fields,
            "imports": imports,
            "path": str(path.relative_to(PROJECT_ROOT)),
        })

    local_types = {entry["name"]: entry for entry in entries}
    for entry in entries:
        entry["local_types"] = local_types
    return entries


def parse_string_constants(text: str) -> dict[str, str]:
    constants = {}
    for match in re.finditer(r'(?:private|public|protected)\s+static\s+final\s+String\s+(\w+)\s*=\s*"([^"]*)";', text):
        constants[match.group(1)] = match.group(2)
    return constants


def extract_annotation_block_start(text: str, mapping_start: int, class_body_start: int) -> int:
    block_start = text.rfind("\n", class_body_start, mapping_start) + 1
    while block_start > class_body_start:
        previous_newline = text.rfind("\n", class_body_start, block_start - 2)
        line_start = previous_newline + 1
        line = text[line_start:block_start].strip()
        if line.startswith("@") or line == "":
            block_start = line_start
            continue
        break
    return block_start


def extract_method_signature(text: str, public_start: int) -> tuple[str, str, int]:
    open_idx = text.find("(", public_start)
    close_idx = find_matching(text, open_idx)
    signature_head = re.sub(r"\s+", " ", text[public_start:open_idx]).strip()
    method_name = signature_head.split()[-1]
    params = text[open_idx + 1 : close_idx]
    body_start = text.find("{", close_idx)
    return method_name, params, body_start


def resolve_annotation_value(value: str | None, constants: dict[str, str]) -> str | None:
    candidate = unquote(value)
    if candidate is None:
        return None
    return constants.get(candidate, candidate)


def parse_param_name(annotation_args: dict, fallback: str, constants: dict[str, str]) -> str:
    if annotation_args["positional"]:
        candidate = resolve_annotation_value(annotation_args["positional"][0], constants)
        if candidate and not candidate.isupper():
            return candidate
    for key in ("value", "name", "path"):
        candidate = resolve_annotation_value(annotation_args["named"].get(key), constants)
        if candidate and not candidate.isupper():
            return candidate
    return fallback


def parse_method_parameters(params_text: str) -> list[dict]:
    params = []
    for part in split_top_level(params_text):
        segment = part.strip()
        if not segment:
            continue
        annotations = re.findall(r"@\w+(?:\([^)]*\))?", segment)
        cleaned = strip_annotations(segment)
        cleaned = re.sub(r"\s+", " ", cleaned).strip()
        if " " not in cleaned:
            continue
        type_name, param_name = cleaned.rsplit(" ", 1)
        params.append({
            "raw": segment,
            "annotations": annotations,
            "type": normalize_type(type_name),
            "name": param_name.strip(),
        })
    return params


def parse_mapping(annotation_block: str) -> dict | None:
    for annotation_name, method in HTTP_METHODS.items():
        text = extract_annotation_text(annotation_block, annotation_name)
        if text:
            args = parse_annotation_args(text)
            path = ""
            if args["positional"]:
                path = unquote(args["positional"][0]) or ""
            path = unquote(args["named"].get("value")) or unquote(args["named"].get("path")) or path
            consumes = unquote(args["named"].get("consumes"))
            return {"method": method, "path": path or "", "consumes": consumes}

    request_mapping = extract_annotation_text(annotation_block, "RequestMapping")
    if request_mapping:
        args = parse_annotation_args(request_mapping)
        method_expr = args["named"].get("method")
        if method_expr:
            method_name = method_expr.split(".")[-1]
            path = unquote(args["named"].get("value")) or unquote(args["named"].get("path")) or ""
            return {"method": method_name, "path": path, "consumes": unquote(args["named"].get("consumes"))}
    return None


def parse_controller(path: Path) -> dict | None:
    raw = path.read_text()
    text = strip_comments(raw)
    package_match = re.search(r"package\s+([a-zA-Z0-9_.]+);", text)
    class_match = re.search(r"public\s+class\s+(\w+)", text)
    if not package_match or not class_match:
        return None

    package_name = package_match.group(1)
    class_name = class_match.group(1)
    class_header = text[: class_match.start()]
    class_request_mapping = parse_annotation_args(extract_annotation_text(class_header, "RequestMapping"))
    class_path = (
        unquote(class_request_mapping["named"].get("value"))
        or unquote(class_request_mapping["named"].get("path"))
        or (unquote(class_request_mapping["positional"][0]) if class_request_mapping["positional"] else "")
    )
    tag_args = parse_annotation_args(extract_annotation_text(class_header, "Tag"))
    # Feature = package path between the platform root and controller/, e.g. "staff" or "tenant-secret".
    feature = "-".join(path.relative_to(SRC_ROOT).parts[:-2])
    tag_name = unquote(tag_args["named"].get("name")) or titleize_feature(feature)
    constants = parse_string_constants(text)

    class_body_start = text.find("{", class_match.end()) + 1
    endpoints = []
    mapping_pattern = re.compile(r"@(GetMapping|PostMapping|PutMapping|PatchMapping|DeleteMapping|RequestMapping)\b")

    for mapping_match in mapping_pattern.finditer(text, class_body_start):
        block_start = extract_annotation_block_start(text, mapping_match.start(), class_body_start)
        public_start = text.find("public", mapping_match.end())
        if public_start < 0:
            continue
        between = text[mapping_match.end() : public_start]
        if "class " in between:
            continue

        annotation_block = text[block_start:public_start]
        mapping = parse_mapping(annotation_block)
        if not mapping:
            continue
        method_name, params_text, body_start = extract_method_signature(text, public_start)
        params = parse_method_parameters(params_text)
        summary_args = parse_annotation_args(extract_annotation_text(annotation_block, "Operation"))
        description = unquote(summary_args["named"].get("summary")) or method_name
        detail = unquote(summary_args["named"].get("description"))

        endpoint = {
            "controller": class_name,
            "controllerTag": tag_name,
            "feature": feature,
            "methodName": method_name,
            "method": mapping["method"],
            "path": (class_path or "") + (mapping["path"] or ""),
            "consumes": mapping.get("consumes"),
            "summary": description,
            "details": detail,
            "source": str(path.relative_to(PROJECT_ROOT)),
            "params": params,
            "constants": constants,
        }
        endpoints.append(endpoint)

        if body_start < 0:
            continue

    if not endpoints:
        return None
    return {
        "className": class_name,
        "tagName": tag_name,
        "feature": feature,
        "source": str(path.relative_to(PROJECT_ROOT)),
        "endpoints": endpoints,
        "package": package_name,
    }


def classify_parameter(param: dict) -> str:
    joined = " ".join(param["annotations"])
    if "@RequestBody" in joined:
        return "body"
    if "@PathVariable" in joined:
        return "path"
    if "@RequestParam" in joined:
        if "MultipartFile" in param["type"]:
            return "file"
        return "query"
    if "@CookieValue" in joined:
        return "cookie"
    if "MultipartFile" in param["type"]:
        return "file"
    if param["type"].split("<", 1)[0] in IGNORED_PARAM_TYPES and param["type"].split("<", 1)[0] != "Pageable":
        return "ignored"
    return "query"


def extract_generic_inner(type_name: str) -> str | None:
    if "<" not in type_name or ">" not in type_name:
        return None
    return type_name[type_name.find("<") + 1 : type_name.rfind(">")].strip()


def resolve_type_reference(type_name: str, imports: dict[str, str]) -> str:
    base = type_name.replace("[]", "").strip()
    base = re.sub(r"<.*>", "", base).strip()
    return imports.get(base, base)


def example_for_type(
    type_name: str,
    dto_index: dict,
    enum_index: dict,
    depth: int = 0,
    seen: set | None = None,
    context_entry: dict | None = None,
):
    seen = seen or set()
    clean = normalize_type(type_name)
    base = re.sub(r"<.*>", "", clean).replace("[]", "").strip()
    simple_base = base.split(".")[-1]

    primitive_examples = {
        "String": "sample-string",
        "UUID": SAMPLE_UUID,
        "Long": 1,
        "long": 1,
        "Integer": 1,
        "int": 1,
        "Short": 1,
        "short": 1,
        "Double": 10.5,
        "double": 10.5,
        "Float": 10.5,
        "float": 10.5,
        "Boolean": True,
        "boolean": True,
        "BigDecimal": 1000.0,
        "LocalDate": SAMPLE_DATE,
        "LocalDateTime": SAMPLE_DATETIME,
        "LocalTime": "08:00:00",
        "OffsetDateTime": SAMPLE_DATETIME,
        "Instant": SAMPLE_DATETIME,
        "byte": 0,
        "Byte": 0,
    }
    if clean in primitive_examples:
        return primitive_examples[clean]
    if base in primitive_examples:
        return primitive_examples[base]
    if simple_base in primitive_examples:
        return primitive_examples[simple_base]
    if clean == "byte[]":
        return ""

    if simple_base in {"List", "Set", "Collection"}:
        inner = extract_generic_inner(clean) or "String"
        return [example_for_type(inner, dto_index, enum_index, depth + 1, seen, context_entry)]
    if simple_base == "Map":
        return {}
    if simple_base == "Optional":
        inner = extract_generic_inner(clean) or "String"
        return example_for_type(inner, dto_index, enum_index, depth + 1, seen, context_entry)

    if simple_base in enum_index and enum_index[simple_base]:
        return enum_index[simple_base][0]

    if depth >= 3:
        return {}

    dto = None
    if context_entry and simple_base in context_entry.get("local_types", {}):
        dto = context_entry["local_types"][simple_base]
    if dto is None:
        dto = dto_index.get(simple_base)
    if dto:
        if dto["fqcn"] in seen:
            return {}
        seen = set(seen)
        seen.add(dto["fqcn"])
        return {
            field["name"]: example_for_type(field["type"], dto_index, enum_index, depth + 1, seen, dto)
            for field in dto["fields"]
        }

    if simple_base.endswith("Response") or simple_base.endswith("Request"):
        return {}

    return f"sample-{simple_base[:1].lower()}{simple_base[1:]}" if simple_base else "sample-value"


def format_request_name(endpoint: dict) -> str:
    return f'{endpoint["method"]} {endpoint["path"]}'


def build_url(path: str, query_params: list[dict], endpoint: dict, dto_index: dict, enum_index: dict) -> dict:
    raw = "{{baseUrl}}" + path
    segments = [segment for segment in path.split("/") if segment]
    url = {
        "raw": raw,
        "host": ["{{baseUrl}}"],
        "path": segments,
    }
    path_param_lookup = {}
    for param in endpoint["params"]:
        if classify_parameter(param) == "path":
            annotation = next((item for item in param["annotations"] if item.startswith("@PathVariable")), None)
            name = parse_param_name(parse_annotation_args(annotation), param["name"], endpoint["constants"])
            path_param_lookup[name] = param["type"]
    variables = []
    for match in re.finditer(r"\{([^}]+)\}", path):
        param_name = match.group(1)
        sample_value = example_for_type(path_param_lookup.get(param_name, "UUID"), dto_index, enum_index)
        variables.append({"key": param_name, "value": str(sample_value)})
    if variables:
        url["variable"] = variables
    if query_params:
        url["query"] = query_params
    return url


def make_postman_item(endpoint: dict, dto_index: dict, enum_index: dict) -> dict:
    query = []
    headers = [{"key": "Accept", "value": "application/json"}]
    body = None
    request_dto = None
    request_entry = None

    for param in endpoint["params"]:
        kind = classify_parameter(param)
        base_type = re.sub(r"<.*>", "", param["type"]).strip()
        if base_type in IGNORED_PARAM_TYPES and base_type != "Pageable":
            continue
        if kind == "ignored":
            continue

        if kind == "path":
            continue

        if base_type == "Pageable":
            pageable_args = parse_annotation_args(next(
                (annotation for annotation in param["annotations"] if annotation.startswith("@PageableDefault")),
                None,
            ))
            size_default = resolve_annotation_value(pageable_args["named"].get("size"), endpoint["constants"]) or "20"
            sort_default = resolve_annotation_value(pageable_args["named"].get("sort"), endpoint["constants"]) or "createdAt"
            query.extend([
                {"key": "page", "value": "0", "description": "int", "disabled": False},
                {"key": "size", "value": str(size_default), "description": "int", "disabled": False},
                {"key": "sort", "value": str(sort_default), "description": "String", "disabled": False},
            ])
            continue

        if kind == "query":
            request_param_args = parse_annotation_args(next(
                (annotation for annotation in param["annotations"] if annotation.startswith("@RequestParam")),
                None,
            ))
            query_name = parse_param_name(request_param_args, param["name"], endpoint["constants"])
            default_value = resolve_annotation_value(request_param_args["named"].get("defaultValue"), endpoint["constants"])
            value = default_value if default_value is not None else example_for_type(param["type"], dto_index, enum_index)
            query.append({
                "key": query_name,
                "value": str(value),
                "description": param["type"],
                "disabled": request_param_args["named"].get("required") == "false",
            })
            continue

        if kind == "cookie":
            cookie_args = parse_annotation_args(next(
                (annotation for annotation in param["annotations"] if annotation.startswith("@CookieValue")),
                None,
            ))
            cookie_name = parse_param_name(cookie_args, param["name"], endpoint["constants"])
            headers.append({"key": "Cookie", "value": f"{cookie_name}={{{{{cookie_name}}}}}"})
            continue

        if kind == "file":
            request_param_args = parse_annotation_args(next(
                (annotation for annotation in param["annotations"] if annotation.startswith("@RequestParam")),
                None,
            ))
            file_key = parse_param_name(request_param_args, param["name"], endpoint["constants"])
            body = {
                "mode": "formdata",
                "formdata": [
                    {"key": file_key, "type": "file", "src": ""}
                ],
            }
            continue

        if kind == "body":
            request_dto = re.sub(r"<.*>", "", param["type"]).strip()
            request_entry = dto_index.get(request_dto)
            example_body = example_for_type(request_dto, dto_index, enum_index, context_entry=request_entry)
            headers.append({"key": "Content-Type", "value": "application/json"})
            body = {
                "mode": "raw",
                "raw": json.dumps(example_body, indent=2),
                "options": {"raw": {"language": "json"}},
            }

    if body is None and endpoint.get("consumes") == "MediaType.MULTIPART_FORM_DATA_VALUE":
        body = {"mode": "formdata", "formdata": []}

    if (endpoint["method"], endpoint["path"]) not in PUBLIC_ENDPOINTS:
        headers.append({"key": "Authorization", "value": "Bearer {{access_token}}"})

    if endpoint["path"].startswith("/api/platform"):
        headers.append({"key": "X-Platform-Key", "value": "{{platform_key}}"})

    description_lines = [endpoint["summary"]]
    if endpoint.get("details"):
        description_lines.append("")
        description_lines.append(endpoint["details"])
    description_lines.append("")
    description_lines.append(f'Source: {endpoint["source"]}')
    if request_dto:
        description_lines.append(f"Request DTO: {request_dto}")

    item = {
        "name": format_request_name(endpoint),
        "request": {
            "method": endpoint["method"],
            "header": headers,
            "url": build_url(endpoint["path"], query, endpoint, dto_index, enum_index),
            "description": "\n".join(description_lines),
        },
        "response": [],
    }
    if body:
        item["request"]["body"] = body

    if endpoint["path"] == "/api/auth/login":
        item["event"] = [
            {
                "listen": "test",
                "script": {
                    "type": "text/javascript",
                    "exec": [
                        "const response = pm.response.json();",
                        "const payload = response.data || {};",
                        "if (payload.accessToken) { pm.collectionVariables.set('access_token', payload.accessToken); }",
                        "if (payload.changeToken) { pm.collectionVariables.set('change_token', payload.changeToken); }",
                        "const setCookie = pm.response.headers.get('Set-Cookie') || '';",
                        "const match = setCookie.match(/refresh_token=([^;]+)/);",
                        "if (match) { pm.collectionVariables.set('refresh_token', match[1]); }",
                    ],
                },
            }
        ]
    elif endpoint["path"] == "/api/auth/refresh":
        item["event"] = [
            {
                "listen": "test",
                "script": {
                    "type": "text/javascript",
                    "exec": [
                        "const response = pm.response.json();",
                        "const payload = response.data || {};",
                        "if (payload.accessToken) { pm.collectionVariables.set('access_token', payload.accessToken); }",
                    ],
                },
            }
        ]
    return item


def build_collection(controllers: list[dict], dto_index: dict, enum_index: dict) -> dict:
    folders = defaultdict(list)
    for controller in controllers:
        for endpoint in controller["endpoints"]:
            folders[controller["tagName"]].append(make_postman_item(endpoint, dto_index, enum_index))

    ordered_tags = sorted(folders.keys(), key=lambda tag: (tag != "Auth", tag))
    items = [{"name": tag, "item": folders[tag]} for tag in ordered_tags]

    return {
        "info": {
            "name": "Psyllabus Platform API",
            "_postman_id": "psyllabus-platform-api-source-export",
            "description": "Generated from Spring controller and DTO source files.",
            "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
        },
        "variable": [
            {"key": "baseUrl", "value": "http://localhost:8080"},
            {"key": "access_token", "value": ""},
            {"key": "refresh_token", "value": ""},
            {"key": "change_token", "value": ""},
            {"key": "platform_key", "value": "dev-platform-key-change-in-prod"},
        ],
        "item": items,
    }


def build_dto_catalog(dto_entries: list[dict], dto_index: dict, enum_index: dict) -> dict:
    catalog = []
    for entry in sorted(dto_entries, key=lambda item: item["fqcn"]):
        catalog.append({
            "name": entry["name"],
            "fqcn": entry["fqcn"],
            "kind": entry["kind"],
            "path": entry["path"],
            "fields": entry["fields"],
            "example": example_for_type(entry["name"], dto_index, enum_index, context_entry=entry),
        })
    return {"dtos": catalog}


def main() -> None:
    dto_entries = [entry for path in DTO_FILES for entry in parse_dto_file(path)]
    dto_index = {entry["name"]: entry for entry in dto_entries}
    enum_index = {}
    for path in ENUM_FILES:
        parsed = parse_enum_values(path)
        if parsed:
            enum_index[parsed[0]] = parsed[1]

    controllers = [controller for controller in (parse_controller(path) for path in CONTROLLER_DIRS) if controller]
    collection = build_collection(controllers, dto_index, enum_index)
    dto_catalog = build_dto_catalog(dto_entries, dto_index, enum_index)

    export_bundle = {
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "stats": {
            "controllers": len(controllers),
            "endpoints": sum(len(controller["endpoints"]) for controller in controllers),
            "dtos": len(dto_entries),
            "enums": len(enum_index),
        },
        "collection": collection,
        "dtoCatalog": dto_catalog,
    }

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    (OUTPUT_DIR / "psyllabus-postman-collection.json").write_text(json.dumps(collection, indent=2) + "\n")
    (OUTPUT_DIR / "psyllabus-dto-catalog.json").write_text(json.dumps(dto_catalog, indent=2) + "\n")
    (OUTPUT_DIR / "psyllabus-postman-export.json").write_text(json.dumps(export_bundle, indent=2) + "\n")

    print(json.dumps(export_bundle["stats"], indent=2))


if __name__ == "__main__":
    main()
