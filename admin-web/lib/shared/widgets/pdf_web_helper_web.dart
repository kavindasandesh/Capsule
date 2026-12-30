import 'dart:js_interop';
import 'dart:typed_data';

@JS('Blob')
extension type _JSBlob._(JSObject _) implements JSObject {
  external factory _JSBlob(JSArray<JSAny> parts, _BlobPropertyBag options);
}

extension type _BlobPropertyBag._(JSObject _) implements JSObject {
  external factory _BlobPropertyBag({String type});
}

@JS('URL.createObjectURL')
external String _createObjectUrl(_JSBlob blob);

@JS('URL.revokeObjectURL')
external void _revokeObjectUrl(String url);

@JS('window.open')
external void _windowOpen(String url, String target);

@JS('document.createElement')
external _HTMLAnchorElement _createAnchor(String tagName);

extension type _HTMLAnchorElement._(JSObject _) implements JSObject {
  external set href(String value);
  external set download(String value);
  external void click();
}

String _makeBlobUrl(Uint8List bytes, String contentType) {
  final blob = _JSBlob(
    <JSAny>[bytes.toJS].toJS,
    _BlobPropertyBag(type: contentType),
  );
  return _createObjectUrl(blob);
}

/// Opens decrypted PDF bytes in a new browser tab via a temporary Blob URL.
bool openPdfInNewTab(Uint8List bytes, String contentType) {
  final url = _makeBlobUrl(bytes, contentType);
  _windowOpen(url, '_blank');
  Future<void>.delayed(
    const Duration(seconds: 60),
    () => _revokeObjectUrl(url),
  );
  return true;
}

/// Triggers a browser download for decrypted PDF bytes via a temporary Blob URL.
bool downloadPdfFile(Uint8List bytes, String filename, String contentType) {
  final url = _makeBlobUrl(bytes, contentType);
  final anchor = _createAnchor('a')
    ..href = url
    ..download = filename;
  anchor.click();
  Future<void>.delayed(
    const Duration(seconds: 10),
    () => _revokeObjectUrl(url),
  );
  return true;
}
