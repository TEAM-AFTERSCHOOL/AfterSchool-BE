package com.teamafterschool.afterschool.global.common;

import com.teamafterschool.afterschool.global.exception.ErrorResponse;

public record ApiResponse<T>(
        boolean success,
        T data,
        ErrorResponse error
) {

}
