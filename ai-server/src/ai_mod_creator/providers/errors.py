class ProviderError(RuntimeError):
    code = "PROVIDER_ERROR"


class ProviderAuthenticationError(ProviderError):
    code = "PROVIDER_AUTHENTICATION_ERROR"


class ProviderTimeoutError(ProviderError):
    code = "PROVIDER_TIMEOUT"


class ProviderResponseError(ProviderError):
    code = "PROVIDER_RESPONSE_INVALID"


class ProviderRateLimitError(ProviderError):
    code = "PROVIDER_RATE_LIMIT"


class ProviderUnavailableError(ProviderError):
    code = "PROVIDER_UNAVAILABLE"
