package com.ccards.api.controller;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

import com.ccards.api.generated.model.UserResponse;
import com.ccards.api.repository.User;

/** Entity to wire DTO. The response has no field for the password hash, so it cannot leak. */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface UserMapper {

	UserResponse toUserResponse(User user);

}
