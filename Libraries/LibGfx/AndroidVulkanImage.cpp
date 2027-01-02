/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/Types.h>
#include <LibGfx/VulkanImage.h>

#ifdef USE_ANDROID_HARDWARE_BUFFERS

namespace Gfx {

VulkanImage::~VulkanImage()
{
    if (image != VK_NULL_HANDLE)
        vkDestroyImage(context.logical_device, image, nullptr);
    if (memory != VK_NULL_HANDLE)
        vkFreeMemory(context.logical_device, memory, nullptr);
}

ErrorOr<NonnullRefPtr<VulkanImage>> create_vulkan_image_over(VulkanContext const& context, NonnullRefPtr<AndroidHardwareBuffer> buffer, DrawnByOthers drawn_by_others)
{
    if (!context.get_hardware_buffer_properties)
        return Error::from_string_literal("The GPU cannot paint into buffers of the system");

    VkAndroidHardwareBufferPropertiesANDROID buffer_properties {};
    buffer_properties.sType = VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID;
    if (context.get_hardware_buffer_properties(context.logical_device, buffer->buffer(), &buffer_properties) != VK_SUCCESS)
        return Error::from_string_literal("The GPU does not know the buffer");
    if (buffer_properties.memoryTypeBits == 0)
        return Error::from_string_literal("The GPU has no memory for the buffer");

    auto size = buffer->size();
    auto image = make_ref_counted<VulkanImage>(context, buffer);
    image->info = {
        .format = VK_FORMAT_R8G8B8A8_UNORM,
        .extent = { static_cast<u32>(size.width()), static_cast<u32>(size.height()), 1 },
        .tiling = VK_IMAGE_TILING_OPTIMAL,
        .usage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT,
        .sharing_mode = VK_SHARING_MODE_EXCLUSIVE,
        .layout = VK_IMAGE_LAYOUT_UNDEFINED,
        .queue_family = VK_QUEUE_FAMILY_IGNORED,
    };

    VkExternalMemoryImageCreateInfo external_memory_info {};
    external_memory_info.sType = VK_STRUCTURE_TYPE_EXTERNAL_MEMORY_IMAGE_CREATE_INFO;
    external_memory_info.handleTypes = VK_EXTERNAL_MEMORY_HANDLE_TYPE_ANDROID_HARDWARE_BUFFER_BIT_ANDROID;
    VkImageCreateInfo image_info {};
    image_info.sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
    image_info.pNext = &external_memory_info;
    image_info.imageType = VK_IMAGE_TYPE_2D;
    image_info.format = image->info.format;
    image_info.extent = image->info.extent;
    image_info.mipLevels = 1;
    image_info.arrayLayers = 1;
    image_info.samples = VK_SAMPLE_COUNT_1_BIT;
    image_info.tiling = image->info.tiling;
    image_info.usage = image->info.usage;
    image_info.sharingMode = image->info.sharing_mode;
    image_info.initialLayout = image->info.layout;
    if (vkCreateImage(context.logical_device, &image_info, nullptr, &image->image) != VK_SUCCESS)
        return Error::from_string_literal("The GPU cannot make an image over the buffer");

    VkImportAndroidHardwareBufferInfoANDROID import_info {};
    import_info.sType = VK_STRUCTURE_TYPE_IMPORT_ANDROID_HARDWARE_BUFFER_INFO_ANDROID;
    import_info.buffer = buffer->buffer();
    // NB: The specification asks for an allocation that is for the image alone.
    VkMemoryDedicatedAllocateInfo dedicated_info {};
    dedicated_info.sType = VK_STRUCTURE_TYPE_MEMORY_DEDICATED_ALLOCATE_INFO;
    dedicated_info.pNext = &import_info;
    dedicated_info.image = image->image;
    VkMemoryAllocateInfo allocate_info {};
    allocate_info.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    allocate_info.pNext = &dedicated_info;
    allocate_info.allocationSize = buffer_properties.allocationSize;
    allocate_info.memoryTypeIndex = static_cast<u32>(__builtin_ctz(buffer_properties.memoryTypeBits));
    if (vkAllocateMemory(context.logical_device, &allocate_info, nullptr, &image->memory) != VK_SUCCESS)
        return Error::from_string_literal("The GPU cannot use the memory of the buffer");
    if (vkBindImageMemory(context.logical_device, image->image, image->memory, 0) != VK_SUCCESS)
        return Error::from_string_literal("The GPU cannot give the memory of the buffer to the image");
    // NB: An image with an undefined layout loses what is in it at its first use.
    if (drawn_by_others == DrawnByOthers::Yes) {
        image->info.layout = VK_IMAGE_LAYOUT_GENERAL;
        image->info.queue_family = VK_QUEUE_FAMILY_FOREIGN_EXT;
    }
    return image;
}

}

#endif
